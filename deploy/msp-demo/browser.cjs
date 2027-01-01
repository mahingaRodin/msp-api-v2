const {chromium}=require("playwright");
const fs=require("node:fs");
const env=Object.fromEntries(fs.readFileSync(__dirname+"/.env","utf8").trim().split(/\r?\n/).map(s=>s.split("=")));
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||undefined});
 try{
 for(const manager of [false,true]){
 const returns=process.argv.includes("--return");
 const story=process.argv.includes("--story")||returns;
 if(returns&&manager)continue;
 const page=await browser.newPage({viewport:{width:manager||story?1440:390,height:900}});
 page.setDefaultTimeout(15000);
 await page.route("**/*",route=>route.request().url().startsWith("http://127.0.0.1:8080/")?route.continue():route.abort());
 page.on("response",r=>{if(r.url().includes("/api/"))console.log(r.status(),new URL(r.url()).pathname.split("/").slice(0,3).join("/"))});
 page.on("framenavigated",f=>console.log(new URL(f.url()).pathname));
 page.on("pageerror",e=>console.log(e.name));
 await page.goto("http://127.0.0.1:8080/login",{waitUntil:"networkidle"});
 await page.locator('[name=email]').fill((manager?"branch":"cashier")+(returns?"2-":"1-")+env.DEMO_ID+"@example.invalid");
 await page.locator('[name=password]').fill(manager?env.LOGIN_3:returns?env.LOGIN_2:env.LOGIN_1);
 await page.locator('button[type=submit]').click();
 await page.waitForURL(manager?"**/branch**":"**/pos**");
 if(story){
   const button=(name)=>page.getByRole("button",{name,exact:true});
   const dialog=page.getByRole("dialog");
   const submit=async name=>dialog.getByRole("button",{name,exact:true}).click();
   if(!manager){
     await button("Start shift").click();
     await dialog.locator("input").first().fill(returns?"10000":"0");
     await submit("Start shift");
     await button("Close shift").waitFor();
     let orderId;
     for(const price of returns?[15000,5000]:[85000,40000]){
       await page.getByText("Demo pack "+price,{exact:true}).first().click();
       if(price!==40000)await page.getByPlaceholder("0.00").fill(String(price));
       else await page.getByText("Mobile (simulated)",{exact:true}).first().click();
       await page.getByRole("button",{name:/Charge/}).click();
       if(returns)orderId=(await dialog.locator("span.font-mono").first().innerText()).replace("#","");
       await submit("New sale");
     }
     if(returns){
       await page.goto("http://127.0.0.1:8080/pos/refunds",{waitUntil:"networkidle"});
       await button("Process Refund").click();
       const id=page.getByPlaceholder("Enter full Order ID...");
       await id.fill(orderId);
       await id.press("Enter");
       await submit("Confirm Refund");
       page.on("dialog",d=>d.accept());
       const payout=button("Confirm cash paid").first();
       await payout.click();
       await payout.waitFor({state:"hidden"});
       await page.goto("http://127.0.0.1:8080/pos",{waitUntil:"networkidle"});
     }
     await button("Close shift").click();
     await dialog.locator("input").first().fill(returns?"25000":"82000");
     if(returns)await dialog.getByText(/Expected cash.*25,000/).waitFor();
     else await dialog.locator("input").nth(1).fill("Counted twice");
     await submit("Close shift");
     await button("Start shift").waitFor();
     console.log(returns?"Browser return and payout OK":"Browser sale and variance OK");
   }else{
     await page.locator("#daily").getByText(/-.*3,000/).first().waitFor();
     await button("Review difference").first().click();
     await page.getByText("Review difference (0)").waitFor();
     await page.emulateMedia({media:"print"});
     await page.locator("#daily").waitFor();
     await page.emulateMedia({media:"screen"});
     console.log("Browser review and print view OK");
   }
 }
 for(const [route,heading] of manager?[["branch/shifts","Print daily report"]]:[["pos","Demo pack 85000"],["pos/shift","Shift Report"],["pos/refunds","Refund"]]){
 await page.goto("http://127.0.0.1:8080/"+route);
 await page.reload({waitUntil:"networkidle"});
 await page.getByText(heading,{exact:false}).first().waitFor();
 if(new URL(page.url()).pathname!=="/"+route)throw Error("Lost nested route");
 console.log(route,"refresh OK");
 }
 await page.close();
 }
 }finally{await browser.close()}
})().catch(e=>{console.error(e.name,e.message.split("\n")[0].replace(/[a-z0-9-]+@example.invalid/g,"[redacted]"));process.exitCode=1});
