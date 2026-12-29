function discover(config = {}) {
  const cfg = {rounds:2, definitionsPerRound:1, maxTermSize:5,
    maxTerms:4500, maxCandidates:600, theoremLimit:40, ...config};
  const defs = [], facts = [], events = [], tested = new Set();
  const eq = (a,b) => JSON.stringify(a) === JSON.stringify(b);
  const size = t => Array.isArray(t) ? 1+t.slice(1).reduce((n,a)=>n+size(a),0) : 1;
  const show = t => typeof t === "string" ? (t==="O" ? "U.z" : t) :
    `(${t[0]==="S" ? "U.s" : t[0]} ${t.slice(1).map(show).join(" ")})`;
  const sub = (t,e) => Array.isArray(t) ? [t[0],...t.slice(1).map(a=>sub(a,e))] :
    Object.hasOwn(e,t) ? e[t] : t;
  const vars = (l,r) => ["x","y","z"].filter(v=>JSON.stringify([l,r]).includes(`"${v}"`));
  const order = (a,b) => size(a)-size(b) || show(a).localeCompare(show(b));
  const memo = new Map(), signatures = new Set();
  function ev(t,e) {
    if (typeof t === "string") {
      if(t==="O") return 0;
      if(!Object.hasOwn(e,t)) throw Error("unbound variable");
      return e[t];
    }
    const a=ev(t[1],e);
    const value=t[0]==="S" ? a+1 : call(t[0],a,ev(t[2],e));
    if(!Number.isSafeInteger(value)||value<0||value>120) throw Error("evaluation bound");
    return value;
  }
  function call(name,a,b) {
    const k=`${name}:${a}:${b}`;
    if(memo.has(k))return memo.get(k);
    const d=defs.find(d=>d.name===name);
    if(!d||b>35)throw Error("recursion bound");
    let r=ev(d.base,{a});
    for(let p=0;p<b;p++)r=ev(d.step,{a,p,r});
    memo.set(k,r); return r;
  }
  function terms(atoms,ops,depth,limit=Infinity) {
    const levels=[[],atoms];
    for(let n=2;n<=depth;n++){
      const level=[];
      for(const op of ops) {
        if(op==="S")for(const a of levels[n-1])level.push([op,a]);
        else for(let i=1;i<n-1;i++)
          for(const a of levels[i])for(const b of levels[n-1-i])level.push([op,a,b]);
      }
      levels[n]=level.sort(order).slice(0,limit);
    }
    return levels.flat().slice(0,limit);
  }
  function invent(round) {
    const ops=["S",...defs.map(d=>d.name)];
    const base=terms(["O","a"],ops,2), step=terms(["O","a","p","r"],ops,3);
    const candidates=base.flatMap(b=>step.map(s=>({base:b,step:s})))
      .filter(d=>JSON.stringify(d.step).includes('"r"'));
    candidates.sort((d,e)=>size(d.base)+size(d.step)-size(e.base)-size(e.step));
    let count=0;
    for(const d of candidates){
      const samples=[];
      try{
        for(let a=0;a<5;a++){
          let r=ev(d.base,{a});samples.push(r);
          for(let p=0;p<4;p++){r=ev(d.step,{a,p,r});samples.push(r);}
        }
      }catch{continue;}
      if(!samples.some((v,i)=>i>=5 && v!==samples[i-5])||
         !samples.some((v,i)=>i%5!==0 && v!==samples[i-1]))continue;
      const sig=samples.map(v=>v-samples[0]).join(",");
      if(signatures.has(sig))continue;
      signatures.add(sig);
      const name=`f${defs.length+1}`;
      defs.push({...d,name,round,samples});
      events.push({round,kind:"definition",name,base:show(d.base),step:show(d.step)});
      if(++count>=cfg.definitionsPerRound)break;
    }
  }
  function canonical(l,r) {
    function one(a,b){
      const e={};let i=0;
      function visit(t){if(Array.isArray(t))return [t[0],...t.slice(1).map(visit)];
        if(["x","y","z"].includes(t)){if(!Object.hasOwn(e,t))e[t]=["x","y","z"][i++];return e[t];}
        return t;}
      return JSON.stringify([visit(a),visit(b)]);
    }
    return [one(l,r),one(r,l)].sort()[0];
  }
  function candidates() {
    const ts=terms(["O","x","y","z"],["S",...defs.map(d=>d.name)],cfg.maxTermSize,cfg.maxTerms);
    const envs=[];
    for(let x=0;x<4;x++)for(let y=0;y<4;y++)for(let z=0;z<4;z++)envs.push({x,y,z});
    envs.push({x:5,y:1,z:4},{x:2,y:5,z:1},{x:1,y:3,z:5});
    const groups=new Map();
    for(const t of ts){
      try{
        const sig=envs.map(e=>ev(t,e)).join(",");
        if(!groups.has(sig))groups.set(sig,[]);
        groups.get(sig).push(t);
      }catch{}
    }
    const out=[],seen=new Set();
    for(const group of groups.values()){
      group.sort(order);
      for(let j=1;j<group.length;j++)for(let i=0;i<Math.min(j,3);i++){
        const [l,r]=[group[j],group[i]],key=canonical(l,r);
        if(tested.has(key)||seen.has(key))continue;
        if(!vars(l,r).length)continue;
        seen.add(key);out.push({l,r,key});
      }
    }
    const balance=c=>vars(c.l,c.r).filter(v=>JSON.stringify(c.l).includes('"'+v+'"')&&JSON.stringify(c.r).includes('"'+v+'"')).length;
    out.sort((a,b)=>Math.max(size(a.l),size(a.r))-Math.max(size(b.l),size(b.r))||
      size(a.l)+size(a.r)-size(b.l)-size(b.r)||
      balance(b)-balance(a)||vars(b.l,b.r).length-vars(a.l,a.r).length||a.key.localeCompare(b.key));
    return out;
  }
  function match(pattern,t,vs,e){
    if(typeof pattern==="string"&&vs.includes(pattern)){
      if(Object.hasOwn(e,pattern))return eq(e[pattern],t);
      e[pattern]=t;return true;
    }
    if(typeof pattern==="string"||typeof t==="string")return pattern===t;
    return pattern.length===t.length&&pattern[0]===t[0]&&
      pattern.slice(1).every((a,i)=>match(a,t[i+1],vs,e));
  }
  function orient(f){
    const rank=t=>[size(t),Array.isArray(t)&&t[0]==="S"?0:1];
    const a=rank(f.l),b=rank(f.r);
    const cmp=a[0]-b[0]||a[1]-b[1];
    if(!cmp && !f.local)return null;
    const flip=cmp<0;
    const l=flip?f.r:f.l,r=flip?f.l:f.r;
    if(f.vs.some(v=>JSON.stringify(r).includes(`"${v}"`)&&!JSON.stringify(l).includes(`"${v}"`)))return null;
    return {...f,l,r,flip};
  }
  const reflex=t=>`(Eq.refl ${show(t)})`;
  const trans=(a,b)=>`(Eq.trans ${a} ${b})`;
  const sym=p=>`(Eq.symm ${p})`;
  function reduceRoot(t,rules){
    if(Array.isArray(t)&&t[0]!=="S"){
      const d=defs.find(d=>d.name===t[0]),[_,a,b]=t;
      if(d&&(b==="O"||(Array.isArray(b)&&b[0]==="S"))){
        const u=b==="O"?sub(d.base,{a}):sub(d.step,{a,p:b[1],r:[d.name,a,b[1]]});
        if(!eq(t,u))return {t:u,p:`(show ${show(t)} = ${show(u)} from rfl)`};
      }
    }
    for(const rule of rules){
      const e={};
      if(!match(rule.l,t,rule.vs,e)||rule.vs.some(v=>!Object.hasOwn(e,v)))continue;
      const u=sub(rule.r,e);
      if(eq(t,u))continue;
      let p=rule.vs.length?`(${rule.name} ${rule.vs.map(v=>show(e[v])).join(" ")})`:rule.name;
      if(rule.flip)p=sym(p);
      return {t:u,p};
    }
    return null;
  }
  function next(t,rules){
    if(Array.isArray(t)){
      for(let i=1;i<t.length;i++){
        const c=next(t[i],rules);
        if(c){
          const u=t.slice(),ctx=t.slice();u[i]=c.t;ctx[i]="h";
          return {t:u,p:`(congrArg (fun (h : U) => ${show(ctx)}) ${c.p})`};
        }
      }
    }
    return reduceRoot(t,rules);
  }
  function norm(start,rules){
    let t=start,p=reflex(start);const seen=new Set([show(t)]);
    for(let n=0;n<28;n++){
      const c=next(t,rules);
      if(!c||seen.has(show(c.t))||size(c.t)>70)break;
      p=trans(p,c.p);t=c.t;seen.add(show(t));
    }
    return {t,p};
  }
  function equality(l,r,rules){
    const a=norm(l,rules),b=norm(r,rules);
    return eq(a.t,b.t)?trans(a.p,sym(b.p)):null;
  }
  function prove(l,r) {
    if(equality(l,r,[]))return {kind:"definitional"};
    const rules=facts.map(orient).filter(Boolean);
    const direct=equality(l,r,rules);
    if(direct)return {kind:"rewrite",p:direct};
    for(const v of vars(l,r)){
      const zero={ [v]:"O"},k={ [v]:"k"},step={ [v]:["S","k"]},w={ [v]:"w"};
      const b=equality(sub(l,zero),sub(r,zero),rules);
      if(!b)continue;
      const hyp={l:sub(l,k),r:sub(r,k),name:"ih",vs:[],local:true};
      const h=orient(hyp);
      for(const hr of [h,{...h,l:h.r,r:h.l,flip:!h.flip}]){
        const p=equality(sub(l,step),sub(r,step),[hr,...rules]);
        if(p)return {kind:"induction",variable:v,p:
          `(U.rec (motive := fun (w : U) => ${show(sub(l,w))} = ${show(sub(r,w))}) ${b} (fun (k : U) (ih : ${show(sub(l,k))} = ${show(sub(r,k))}) => ${p}) ${v})`};
      }
    }
    return null;
  }
  let attempted=0,unproved=0;
  for(let round=1;round<=cfg.rounds;round++){
    invent(round);
    const roundLimit=Math.min(cfg.theoremLimit,facts.length+Math.ceil(cfg.theoremLimit/cfg.rounds));
    const queue=candidates().slice(0,cfg.maxCandidates);
    for(let pass=0;pass<2;pass++){
      for(const c of queue){
        if(tested.has(c.key))continue;
        attempted++;
        const p=prove(c.l,c.r);
        if(!p){unproved++;continue;}
        tested.add(c.key);
        if(p.kind==="definitional"||p.kind==="rewrite")continue;
        const name=`t${facts.length+1}`,vs=vars(c.l,c.r);
        facts.push({...c,...p,vs,name,round});
        events.push({kind:"proof-candidate",round,name,statement:`${show(c.l)} = ${show(c.r)}`,method:p.kind,variable:p.variable});
        if(facts.length>=roundLimit)break;
      }
      if(facts.length>=roundLimit)break;
    }
    if(facts.length>=cfg.theoremLimit)break;
  }
  const lean=[
    "-- Automatically generated; no Mathlib or external theorem names.",
    "import Init","namespace Genesis","inductive U : Type where","  | z : U","  | s : U → U","",
    ...defs.map(d=>`noncomputable def ${d.name} (a b : U) : U :=\n  U.rec (motive := fun _ => U) ${show(d.base)} (fun (p r : U) => ${show(d.step)}) b\n`),
    ...facts.map(f=>`theorem ${f.name} (${f.vs.join(" ")} : U) : ${show(f.l)} = ${show(f.r)} :=\n  ${f.p}\n#print axioms ${f.name}\n`),
    "end Genesis",""
  ].join("\n");
  return {cfg,defs,facts,events,attempted,unproved,lean};
}

import { mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { spawnSync } from "node:child_process";

// Optional JSON configuration as the first argument.
const config = process.argv[2] ? JSON.parse(process.argv[2]) : {};
const result = discover(config);
mkdirSync("runs", { recursive: true });
const out = mkdtempSync(join("runs", "genesis-"));
const candidate = join(out, "Candidate.lean");
writeFileSync(candidate, result.lean);

// Finite regression checks; this is NOT proof verification.
function evaluate(t, e) {
  if (typeof t === "string") return t === "O" ? 0 : e[t];
  if (t[0] === "S") return evaluate(t[1], e) + 1;
  const d = result.defs.find(f => f.name === t[0]);
  const a = evaluate(t[1], e), b = evaluate(t[2], e);
  if (!Number.isSafeInteger(a) || !Number.isSafeInteger(b) ||
      a < 0 || b < 0 || a > 10000 || b > 10000) throw Error("test bound");
  let value = evaluate(d.base, { a });
  for (let p = 0; p < b; p++) value = evaluate(d.step, { a, p, r: value });
  if (!Number.isSafeInteger(value) || value > 1000000) throw Error("test bound");
  return value;
}
let checked = 0, skipped = 0, counterexamples = [];
for (let x = 0; x <= 7; x++)
  for (let y = 0; y <= 7; y++)
    for (let z = 0; z <= 7; z++)
      for (const f of result.facts) {
        try {
          const left = evaluate(f.l, {x,y,z}), right = evaluate(f.r, {x,y,z});
          checked++;
          if (left !== right) counterexamples.push({ name: f.name, x, y, z, left, right });
        } catch { skipped++; }
      }
const deterministic = discover(config).lean === result.lean;
const report = { status: "unverified", checked, skipped, counterexamples, deterministic };
if (counterexamples.length || !deterministic) {
  report.status = "regression-failed";
} else if (!result.facts.length) {
  report.status = "empty-corpus";
} else {
  const lean = spawnSync(process.env.LEAN || "lean", [candidate], {
    encoding: "utf8", timeout: 120000, maxBuffer: 8 * 1024 * 1024
  });
  const log = (lean.stdout || "") + "\n" + (lean.stderr || "");
  writeFileSync(join(out, "lean.log"), log);
  report.leanExitCode = lean.status;
  report.leanError = lean.error?.message || null;
  // Fail closed: require successful elaboration AND an axiom-free audit
  // for every generated theorem. If a Lean version changes the log format,
  // inspect lean.log and adapt the parser rather than accepting blindly.
  const audited = result.facts.filter(f =>
    log.includes("'Genesis." + f.name + "' does not depend on any axioms")
  ).map(f => f.name);
  report.audited = audited;
  if (!lean.error && lean.status === 0 && audited.length === result.facts.length) {
    report.status = "kernel-verified";
    writeFileSync(join(out, "Verified.lean"), result.lean);
  } else {
    report.status = lean.error ? "lean-unavailable-or-failed" : "lean-rejected-or-audit-incomplete";
  }
}
writeFileSync(join(out, "verification.json"), JSON.stringify(report, null, 2));
writeFileSync(join(out, "discovery.json"), JSON.stringify({
  ...result, facts: result.facts.map(f => ({
    ...f, status: report.status === "kernel-verified" ? "verified" : "provisional",
    dependencies: [...new Set(f.p.match(/\bt\d+\b/g) || [])]
  }))
}, null, 2));
console.log(JSON.stringify({ outputDirectory: out, definitions: result.defs.length,
  proofCandidates: result.facts.length, attempts: result.attempted, ...report }, null, 2));
if (report.status !== "kernel-verified") process.exitCode = 1;
