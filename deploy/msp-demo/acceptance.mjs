import { readFileSync } from "node:fs";
import { randomUUID } from "node:crypto";
import assert from "node:assert/strict";
const env = Object.fromEntries(readFileSync(new URL(".env",import.meta.url),"utf8").trim().split(/\r?\n/).map(l=>l.split("=")));
const base="http://127.0.0.1:8080/api/";
let checks=0;
async function call(path,token,method="GET",body,status=[200,201,204]){
  const r=await fetch(base+path,{method,redirect:"error",headers:{"Content-Type":"application/json",...(token?{Authorization:"Bearer "+token}:{})},body:JSON.stringify(body)});
  if(!status.includes(r.status)) throw Error(method+" "+path.split("/")[0]+" expected "+status+" got "+r.status);
  checks++;
  const text=await r.text();
  return text?JSON.parse(text):null;
}
async function login(i,manager=false){
  const role=manager?"branch":"cashier";
  const {jwt}=await call("auth/login",null,"POST",{email:role+i+"-"+env.DEMO_ID+"@example.invalid",password:env["LOGIN_"+(manager?i+2:i)]});
  assert(jwt);
  const claims=JSON.parse(Buffer.from(jwt.split(".")[1],"base64url"));
  return {...claims,api:(path,...args)=>call(path,jwt,...args)};
}
const shifts="shift-reports/";
const list=r=>r.content??r;
await call(shifts+"current",null,"GET",undefined,[401,403]);
for(const i of [1,2]){
  const c=await login(i), m=await login(i,true), other=await login(3-i,true);
  const products=list(await c.api("products/store/"+c.storeId));
  const stock=async id=>list(await m.api("inventories/branch/"+c.branchId)).find(p=>p.productId===id)?.quantity;
  const reports=()=>m.api(shifts+"branch/"+c.branchId);
  await other.api(shifts+"branch/"+c.branchId,"GET",undefined,[403]);
  const pack=amount=>products.find(p=>p.sellingPrice===amount).id;
  const initial=await stock(pack(5000));
  assert.equal(typeof initial,"number");
  console.log("Shop",i,"catalog, stock and report isolation OK");
  if(process.argv.includes("--inspect"))continue;
  if(process.argv.includes("--restart")){
    const s=(await reports()).filter(s=>s.shiftEnd && s.closeNote==="Demo recount").sort((a,b)=>b.shiftStart.localeCompare(a.shiftStart))[0];
    assert.equal(s.expectedCash,i===1?85000:25000);
    assert.equal(s.variance,i===1?-3000:0);
    assert.equal(s.totalOrders,2);
    assert.equal(s.totalRefunds,i===1?0:5000);
    assert.equal(s.totalSales,i===1?125000:20000);
    if(i===1)assert.equal(s.reviewedBy,m.userId);
    assert.equal(initial,20);
    continue;
  }
  const s=await c.api(shifts+"start?openingFloat="+(i===1?0:10000),"POST");
  const sale=async(price,paymentType="CASH")=>{
    const data={requestId:randomUUID(),shiftId:s.id,branchId:c.branchId,paymentType,items:[{productId:pack(price),quantity:1}]};
    const [a,b]=await Promise.all([1,2].map(()=>c.api("orders","POST",data)));
    assert.equal(a.id,b.id);
    assert.equal(a.status,"COMPLETED");
    return a;
  };
  if(i===1){
    await sale(85000);await sale(40000,"UPI");
  }else{
    await sale(15000);
    const a=await sale(5000);
    assert.equal(await stock(pack(5000)),initial-1);
    const returns=await Promise.all([1,2].map(()=>c.api("refunds","POST",{orderId:a.id,reason:"Demo return"},[200,201,409])));
    const r=returns.find(r=>r.id);
    assert.equal(returns.filter(r=>r.id).length,1);
    assert.equal((await c.api(shifts+"current")).expectedCash,30000);
    await Promise.all([1,2].map(()=>c.api(shifts+"payout/"+r.id,"POST")));
    assert.equal(await stock(pack(5000)),initial);
  }
  const now=await c.api(shifts+"current");
  assert.equal(now.expectedCash,i===1?85000:25000);
  assert.equal(now.totalSales,i===1?125000:20000);
  const close={shiftId:s.id,ledgerVersion:now.ledgerVersion,countedCash:i===1?82000:25000,note:"Demo recount"};
  const end=(data,status)=>c.api(shifts+"end","PATCH",data,status);
  await end({...close,ledgerVersion:0},[409]);
  for(const countedCash of [-1,1.5])await end({...close,countedCash},[400]);
  if(i===1)await end({...close,note:""},[400]);
  const [a,b]=await Promise.all([end(close),end(close)]);
  assert.equal(a.id,b.id);
  assert.equal(a.variance,i===1?-3000:0);
  await end({...close,countedCash:0},[409]);
  await other.api(shifts+s.id,"GET",undefined,[403]);
  if(i===1){
    await c.api(shifts+s.id+"/review","PATCH",undefined,[403]);
    await other.api(shifts+s.id+"/review","PATCH",undefined,[403]);
    assert.equal((await m.api(shifts+s.id+"/review","PATCH")).reviewedBy,m.userId);
  }
  if(i===1 && process.argv.includes("--race")){
    const race=await c.api(shifts+"start?openingFloat=0","POST");
    const data={requestId:randomUUID(),shiftId:race.id,branchId:c.branchId,paymentType:"CASH",items:[{productId:pack(15000),quantity:1}]};
    const attempt={shiftId:race.id,countedCash:0,ledgerVersion:0,note:"Race"};
    const [saleResult,closed]=await Promise.all([c.api("orders","POST",data,[200,409]),end(attempt,[200,409])]);
    assert.notEqual(!!saleResult.id,!!closed.id);
    if(saleResult.id){
      const fresh=await c.api(shifts+"current");
      assert.equal(fresh.expectedCash,15000);
      await end({...attempt,countedCash:15000,ledgerVersion:fresh.ledgerVersion});
    } else assert.equal(closed.expectedCash,0);
    console.log("Sale versus close serialized");
  }
  console.log("Gross, expected, counted, variance",a.totalSales,a.expectedCash,a.countedCash,a.variance);
}
console.log(checks,"HTTP assertions passed");
