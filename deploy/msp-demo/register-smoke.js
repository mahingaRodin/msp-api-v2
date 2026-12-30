import http from "k6/http";
import { check, sleep } from "k6";
export const options = {vus: 4, duration: "20s", thresholds: {http_req_failed:["rate<0.02"],http_req_duration:["p(95)<800"],checks:["rate==1"]}};
const base="http://api:5000/api/";
const env=Object.fromEntries(open("/config").trim().split(/\r?\n/).filter(s=>s.startsWith("DEMO_ID=")||s.startsWith("LOGIN_3=")).map(l=>l.split("=")));
export function setup(){
 const auth=http.post(base+"auth/login",JSON.stringify({email:"branch1-"+env.DEMO_ID+"@example.invalid",password:env.LOGIN_3}),{headers:{"Content-Type":"application/json"}});
 if(auth.status!==200)throw Error("Manager login failed");
 return {jwt:auth.json("jwt"),branch:auth.json("user.branchId")};
}
export default function(data){
 for(const url of ["shift-reports/branch/","inventories/branch/"]){
   const result=http.get(base+url+data.branch,{headers:{Authorization:"Bearer "+data.jwt}});
   check(result,{"scope reads succeed":r=>r.status===200});
 }
 sleep(.25);
}
