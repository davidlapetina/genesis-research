package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Bounded, reference-isolated qualification of benchmark difficulty and executable procedure leverage. */
public final class OpportunityBench028 {
    private static final Path PROTOCOL=Path.of("V028_RESEARCH_PROTOCOL.md");
    private static final int WALL=3200, WORK=4096, LONG=12800, LARGE=32768;
    private static final List<String> FAMILIES=List.of("recursive","scoped");

    record Program(String id,String family,Spec spec,List<Goal> goals,String structure) {}
    record Profile(int seed,String shape) {}
    record ScopedProfile(String name,String territory,String combine,String observer,Term observerBody) {}
    record Target(Program program,int slot) { Goal goal() { return program.goals().get(slot); } }
    record Receipt(LeanVerifier.Outcome audit,String source,long nanos) {
        boolean verified() { return audit.decision().status()==LeanVerifier.Status.VERIFIED; }
    }
    record Proof(String term,List<String> actions,int work) {}
    record Trial(String program,String family,int slot,String arm,int wallCap,int workCap,String status,
                 int work,long elapsedNanos,long verificationNanos,List<String> sources,String procedureOutcome) {
        boolean solved() { return status.equals("VERIFIED"); }
    }
    record Candidate(String status,int work,List<Receipt> receipts) {}
    record Link(Term to,String proof) {}
    record Selection(int slot,boolean tuningQualified,int proved,int targets) {}

    public static void main(String[] args) throws Exception {
        Factory012.check(PROTOCOL,args[1]);
        var out=Files.createDirectory(Path.of(args[0]));
        var verifier=ObservationStudy.verifier();
        var donors=donors(out.resolve("donors"),verifier);
        Storage015.commit(out.resolve("library.json"),donors);
        var tuning=panel(false);
        assertStructuralPrograms(tuning,List.of());
        Storage015.commit(out.resolve("tuning-commitment.json"),tuning);
        var tuningProofs=feasibility(out.resolve("tuning-feasibility"),targets(tuning,0,1,2),verifier);
        Storage015.commit(out.resolve("tuning-feasibility.json"),tuningProofs);

        var rows=new ArrayList<Trial>();
        for(var target:targets(tuning,0,1,2))
            for(int wall:List.of(WALL,LONG)) for(int work:List.of(WORK,LARGE))
                rows.add(trial(out.resolve("tuning"),target,"withheld",wall,work,donors,verifier));
        Storage015.commit(out.resolve("tuning.json"),rows);
        var configs=choose(rows,tuningProofs);
        Storage015.commit(out.resolve("selection.json"),Map.of("protocol",args[1],"configs",configs,
            "bank",Curriculum.sha(out.resolve("library.json"))));
        var confirm=panel(true);
        assertStructuralPrograms(tuning,confirm);
        Storage015.commit(out.resolve("confirmation-commitment.json"),confirm);
        var cases=new ArrayList<Target>();
        for(var program:confirm) {
            cases.add(new Target(program,0));
            cases.add(new Target(program,configs.get(program.family()).slot()));
        }
        Storage015.commit(out.resolve("confirmation-targets.json"),cases);
        var confirmationProofs=feasibility(out.resolve("confirmation-feasibility"),cases,verifier);
        Storage015.commit(out.resolve("confirmation-feasibility.json"),confirmationProofs);
        var assessment=new ArrayList<Trial>();
        for(var target:cases) {
            for(String arm:List.of("withheld","automatic","forced"))
                assessment.add(trial(out.resolve("confirmation"),target,arm,WALL,WORK,donors,verifier));
            assessment.add(trial(out.resolve("confirmation"),target,"forced",LONG,LARGE,donors,verifier));
        }
        Storage015.commit(out.resolve("confirmation.json"),assessment);
        verificationProbe(out.resolve("verification-probe"),verifier);
        writeGate(out,assessment,confirmationProofs,configs);
    }

    private static Map<String,String> donors(Path root,LeanVerifier verifier) throws Exception {
        Files.createDirectory(root);
        var recursive=recursive(new Profile(280002,"list-fold"));
        var scoped=scoped(new ScopedProfile("scope-donor","arithmetic","plus","U.s",t("U.s",t("a"))));
        var bank=new LinkedHashMap<String,String>();
        var generic=deriveGeneric(recursive.spec(),recursive.goals().getFirst(),LARGE);
        if(generic.term()!=null && generic.actions().contains("GENERALIZE")) {
            var receipt=submit(root.resolve("recursive"),recursive.spec(),List.of(),"donor",recursive.goals().getFirst(),generic.term(),verifier,LONG);
            Storage015.commit(root.resolve("recursive-trace.json"),generic);
            if(receipt.verified()) {
                var test=Files.createDirectory(root.resolve("recursive-application"));
                var application=attempt(test,"recursive",new Target(recursive,1),LARGE,
                    System.nanoTime()+LONG*1_000_000L,verifier);
                Storage015.commit(test.resolve("result.json"),application);
                if(application.status().equals("VERIFIED")) bank.put("recursive",receipt.audit().sourceSha256());
            }
        }
        var goal=scoped.goals().get(2);
        var engine=new Congruence(goal.premises(),LARGE,System.nanoTime()+LONG*1_000_000L);
        var path=engine.solve(goal.conclusion().left(),goal.conclusion().right());
        if(path==null) return bank;
        var term=binders(goal,path);
        var receipt=submit(root.resolve("scoped"),scoped.spec(),List.of(),"donor",goal,term,verifier,LONG);
        Storage015.commit(root.resolve("scoped-trace.json"),new Proof(term,List.of("PREMISE_PATH","CONGRUENCE"),engine.work));
        if(receipt.verified() && receipt.audit().decision().dependencies().containsAll(List.of("Eq.trans","congrArg")))
            bank.put("scoped",receipt.audit().sourceSha256());
        return bank;
    }

    private static List<Program> panel(boolean confirm) {
        if(!confirm) return List.of(
            recursive(new Profile(280003,"list-fold")),recursive(new Profile(280008,"tree-fold")),
            scoped(new ScopedProfile("scope-tune-list","lists","cat","rev",t("rev",t("a")))),
            scoped(new ScopedProfile("scope-tune-tree","trees","Tree.fork","mirror",t("mirror",t("a")))));
        return List.of(recursive(new Profile(280011,"tree-fold")),recursive(new Profile(280012,"tree-fold")),
            recursive(new Profile(280013,"tree-fold")),
            scoped(new ScopedProfile("scope-confirm-unary","arithmetic","times","times",t("times",t("U.s",t("U.s",t("U.z"))),t("a")))),
            scoped(new ScopedProfile("scope-confirm-list","lists","cat","sumS",t("sumS",t("a")))),
            scoped(new ScopedProfile("scope-confirm-tree","trees","Tree.fork","flatten",t("flatten",t("a")))));
    }

    private static Program recursive(Profile profile) {
        var world=ProofFirst021.world("v028",profile.shape(),profile.seed());
        var material=ProofFirst021.make(world);
        var general=material.recipes().getFirst().goal();
        var fixed=material.recipes().get(1).goal();
        var scoped=new Goal(List.of(general.binders().getFirst(),Sort.U,Sort.U),null,
            List.of(new Eq(t("x1"),t("x2"))),new Eq(general.conclusion().left(),t("frontB",t("x0"),t("x2"))));
        String structure=profile.shape()+"/"+(profile.seed()%3==0?"accumulator-plus":"accumulator-successor")+
            "/"+(profile.shape().equals("tree-fold")?profile.seed()%2:"single-branch");
        return new Program("fold-"+profile.seed(),"recursive",material.spec(),List.of(general,fixed,scoped),structure);
    }

    private static Program scoped(ScopedProfile p) {
        var base=Territory018.spec(p.territory());
        var focus=base.focus();
        var out=base.sort(p.observerBody(),Map.of("a",focus));
        var declarations=new ArrayList<>(base.basis());
        var ops=new ArrayList<>(base.ops());
        var rules=new ArrayList<>(base.rules());
        define(declarations,ops,rules,"scopeView",out,List.of(focus),p.observerBody());
        define(declarations,ops,rules,"scopeCombine",focus,List.of(focus,focus),t(p.combine(),t("a"),t("b")));
        var spec=new Spec(base.name(),focus,ops,declarations,rules);
        var a=t("x0");var b=t("x1");var c=t("x2");var d=t("x3");var e=t("x4");var f=t("x5");
        var first=new Eq(a,b);var second=new Eq(b,c);
        var direct=new Goal(List.of(focus,focus,focus),null,List.of(second,first),new Eq(a,c));
        var lifted=new Goal(List.of(focus,focus,focus),null,List.of(first,second),new Eq(view(a),view(c)));
        var middle=new Eq(view(combine(b,d)),view(combine(c,e)));
        var coordinated=new Goal(List.of(focus,focus,focus,focus,focus,focus),null,List.of(middle,new Eq(f,e),first),
            new Eq(view(combine(a,d)),view(combine(c,f))));
        return new Program(p.name(),"scoped",spec,List.of(direct,lifted,coordinated),
            p.territory()+"/"+p.combine()+"/"+p.observer());
    }

    private static void define(List<Declaration> declarations,List<Op> ops,List<Rule> rules,String name,Sort out,
                               List<Sort> parameters,Term body) {
        var local=parameters.size()==1?List.of("a"):List.of("a","b");
        var types=parameters.stream().map(Enum::name).toList();
        ops.add(new Op(name,out,parameters,false));
        declarations.add(new Declaration("Genesis."+name,"definition","noncomputable def "+name+" : "+
            String.join(" → ",types)+" → "+out+" := fun "+String.join(" ",local)+" => "+body.lean(),null));
        var aliases=new HashMap<String,Term>();
        var patterns=new HashMap<String,Term>();
        var vars=new ArrayList<Term>();
        var wild=new ArrayList<Term>();
        for(int i=0;i<local.size();i++) {
            vars.add(t("x"+i)); wild.add(t("$"+local.get(i)));
            aliases.put(local.get(i),vars.getLast());patterns.put(local.get(i),wild.getLast());
        }
        String id="compute"+rules.size();
        var goal=new Goal(parameters,null,List.of(),new Eq(new Term(name,vars),substitute(body,aliases)));
        declarations.add(new Declaration("Genesis."+id,"theorem","theorem "+id+" : "+goal.lean()+" := fun "+
            String.join(" ",vars.stream().map(Term::name).toList())+" => rfl",null));
        rules.add(new Rule(new Term(name,wild),substitute(body,patterns)));
    }

    private static Term view(Term value) { return t("scopeView",value); }
    private static Term combine(Term a,Term b) { return t("scopeCombine",a,b); }

    private static String scopeReference(int slot) {
        if(slot==0) return "fun x0 x1 x2 prem0 prem1 => Eq.trans prem1 prem0";
        if(slot==1) return "fun x0 x1 x2 prem0 prem1 => congrArg scopeView (Eq.trans prem0 prem1)";
        return "fun x0 x1 x2 x3 x4 x5 prem0 prem1 prem2 => "+
            "Eq.trans (congrArg (fun z => scopeView (scopeCombine z x3)) prem2) "+
            "(Eq.trans prem0 (congrArg (fun z => scopeView (scopeCombine x2 z)) (Eq.symm prem1)))";
    }

    private static void assertStructuralPrograms(List<Program> first,List<Program> second) {
        var structures=new HashSet<String>();
        for(var programs:List.of(first,second)) for(var p:programs) {
            if(!structures.add(p.structure())) throw new IllegalStateException("Duplicate structural program " +p.id());
            for(var goal:p.goals()) p.spec().check(goal);
        }
    }

    private static List<Target> targets(List<Program> programs,int... slots) {
        var result=new ArrayList<Target>();
        for(var p:programs) for(int slot:slots) result.add(new Target(p,slot));
        return result;
    }

    private static Map<String,Boolean> feasibility(Path root,List<Target> targets,LeanVerifier verifier) throws Exception {
        Files.createDirectory(root);
        var results=new LinkedHashMap<String,Boolean>();
        var reference=new HashMap<String,Declaration>();
        for(var target:targets) {
            var p=target.program();
            var folder=Files.createDirectory(root.resolve(key(target)));
            var prior=new ArrayList<Declaration>();
            String term;
            if(p.family().equals("scoped")) term=scopeReference(target.slot());
            else {
                if(!reference.containsKey(p.id())) {
                    var g=p.goals().getFirst();
                    var proof=deriveGeneric(p.spec(),g,LARGE);
                    if(proof.term()!=null) {
                        var r=submit(folder.resolve("generic"),p.spec(),List.of(),"feasibleGeneric",g,proof.term(),verifier,LONG);
                        if(r.verified()) reference.put(p.id(),certified("feasibleGeneric",g,proof.term(),r));
                    }
                }
                var lemma=reference.get(p.id());
                if(lemma==null) {
                    results.put(key(target),false);
                    continue;
                }
                prior.add(lemma);
                term=switch(target.slot()) {
                    case 0 -> "feasibleGeneric";
                    case 1 -> "fun x0 => feasibleGeneric x0 "+target.goal().conclusion().left().args().get(1).lean();
                    default -> "fun x0 x1 x2 prem0 => Eq.trans (feasibleGeneric x0 x1) (congrArg (frontB x0) prem0)";
                };
            }
            var receipt=submit(folder.resolve("goal"),p.spec(),prior,"feasibleGoal",target.goal(),term,verifier,LONG);
            results.put(key(target),receipt.verified());
        }
        return results;
    }

    private static String key(Target target) { return target.program().id()+"-"+target.slot(); }

    private static Map<String,Selection> choose(List<Trial> rows,Map<String,Boolean> feasible) {
        var configs=new LinkedHashMap<String,Selection>();
        for(var family:FAMILIES) {
            double best=Double.POSITIVE_INFINITY;
            for(int slot:List.of(1,2)) {
                var subset=rows.stream().filter(r->r.family().equals(family)&&r.wallCap()==WALL&&r.workCap()==WORK&&
                    (r.slot()==0||r.slot()==slot)).toList();
                int proved=(int)subset.stream().filter(Trial::solved).count();
                double rate=(double)proved/subset.size();
                boolean admitted=subset.stream().allMatch(r->feasible.get(r.program()+"-"+r.slot()));
                double penalty=admitted&&rate>=.25&&rate<=.75?0:1;
                double objective=penalty+Math.abs(rate-.5);
                if(objective<best) { best=objective;configs.put(family,new Selection(slot,penalty==0,proved,subset.size())); }
            }
        }
        return configs;
    }

    private static Proof deriveGeneric(Spec spec,Goal goal,int cap) throws Exception {
        return deriveGeneric(spec,goal,cap,System.nanoTime()+LONG*1_000_000L);
    }

    private static Proof deriveGeneric(Spec spec,Goal goal,int cap,long deadline) throws Exception {
        var env=new AgentEnvironment021(spec,goal,List.of());
        var actions=new ArrayList<String>();
        int work=0;
        var step=env.stepBounded(Action.simple(Kind.GENERALIZE,0),cap);
        work+=step.work();actions.add("GENERALIZE");
        if(!step.admitted()) return new Proof(null,actions,work);
        for(int i=0;i<16&&env.focus()!=null&&work<cap&&remaining(deadline)>0;i++) {
            step=env.stepBounded(Action.simple(Kind.NORMALIZE,0),cap-work);
            work+=step.work();actions.add("NORMALIZE");
            if(step.admitted()) continue;
            var state=env.focus();
            int slot=-1;
            for(int j=0;j<state.scope().size();j++) {
                var b=state.scope().get(j);
                if(b.sort()==Sort.U&&(state.equation().left().contains(b.name())||state.equation().right().contains(b.name()))) {
                    slot=j; break;
                }
            }
            if(slot<0||work==cap) break;
            step=env.stepBounded(Action.simple(Kind.INDUCT,slot),cap-work);
            work+=step.work();actions.add("INDUCT");
            if(!step.admitted()) break;
        }
        return new Proof(env.focus()==null?env.certificate():null,actions,work);
    }

    private static Receipt submit(Path path,Spec spec,List<Declaration> known,String name,Goal goal,String term,
                                  LeanVerifier verifier,long cap) throws Exception {
        var declarations=new ArrayList<>(spec.basis());declarations.addAll(known);
        long start=System.nanoTime();
        var audit=verifier.verify(path,declarations.stream().map(Declaration::source).toList(),
            declarations.stream().map(Declaration::name).toList(),"Genesis."+name,"theorem",declaration(name,goal,term),cap);
        var receipt=new Receipt(audit,path.resolve("Candidate.lean").toString(),System.nanoTime()-start);
        Storage015.commit(path.resolve("receipt.json"),receipt);
        return receipt;
    }

    private static String declaration(String name,Goal goal,String term) {
        return "theorem "+name+" : "+goal.lean()+" := "+term;
    }

    private static Declaration certified(String name,Goal goal,String term,Receipt receipt) {
        if(!receipt.verified()) throw new IllegalStateException("Uncertified lemma");
        return new Declaration("Genesis."+name,"theorem",declaration(name,goal,term),receipt.audit().decision());
    }


    private static Trial trial(Path root,Target target,String arm,int wall,int work,Map<String,String> bank,
                               LeanVerifier verifier) throws Exception {
        var path=root.resolve(key(target)+"-"+arm+"-"+wall+"-"+work);
        Files.createDirectories(path);
        long start=System.nanoTime(),deadline=start+wall*1_000_000L;
        int charged=0;
        var receipts=new ArrayList<String>();
        long verification=0;
        String decision="WITHHELD";
        boolean verified=false;
        if(!arm.equals("withheld")) {
            var picked=arm.equals("forced")?target.program().family():select(target);
            int allowance=arm.equals("automatic")?work/2:work;
            long time=arm.equals("automatic")?start+wall*500_000L:deadline;
            var candidate=picked==null||!bank.containsKey(picked)?new Candidate("ABSENT",0,List.of()):
                attempt(path,picked,target,allowance,time,verifier);
            charged+=candidate.work();
            receipts.addAll(candidate.receipts().stream().map(Receipt::source).toList());
            verification+=candidate.receipts().stream().mapToLong(Receipt::nanos).sum();
            decision=candidate.status();
            verified=decision.equals("VERIFIED");
        }
        if(!verified&&!arm.equals("forced")&&charged<work&&remaining(deadline)>0) {
            var c=control(path,target,work-charged,deadline,verifier);
            charged+=c.work();
            verification+=c.verification();
            receipts.addAll(c.sources());
            verified=c.solved();
        }
        if(charged>work) throw new IllegalStateException("Exceeded work budget");
        long elapsed=System.nanoTime()-start;
        String status=elapsed>wall*1_000_000L?"WALL_CENSORED":verified?"VERIFIED":
            charged==work?"WORK_CENSORED":"UNRESOLVED";
        var row=new Trial(target.program().id(),target.program().family(),target.slot(),arm,wall,work,status,
            charged,elapsed,verification,receipts,decision);
        Storage015.commit(path.resolve("trial.json"),row);
        return row;
    }

    private static String select(Target target) {
        if(accumulator(target.goal())!=null) return "recursive";
        if(!target.goal().premises().isEmpty()) return "scoped";
        return null;
    }

    private static List<Term> accumulator(Goal goal) {
        var l=goal.conclusion().left();var r=goal.conclusion().right();
        if(l.args().size()!=2||r.args().size()!=2||l.name().equals(r.name())||
            !l.args().getFirst().equals(r.args().getFirst())) return null;
        return List.of(l,r);
    }

    private static Candidate attempt(Path path,String procedure,Target target,int work,long deadline,
                                     LeanVerifier verifier) throws Exception {
        var spec=target.program().spec();
        var goal=target.goal();
        var receipts=new ArrayList<Receipt>();
        var context=new ArrayList<Declaration>();
        String term;
        int charged;
        if(procedure.equals("recursive")) {
            var expressions=accumulator(goal);
            if(expressions==null) return new Candidate("INAPPLICABLE",1,receipts);
            var l=expressions.getFirst();var r=expressions.getLast();
            var scope=environment(goal.binders());
            var s=spec.sort(l.args().getFirst(),scope);
            var u=spec.sort(l.args().getLast(),scope);
            if(spec.sort(r.args().getLast(),scope)!=u) return new Candidate("INAPPLICABLE",1,receipts);
            var generic=new Goal(List.of(s,u),null,List.of(),
                new Eq(t(l.name(),t("x0"),t("x1")),t(r.name(),t("x0"),t("x1"))));
            var proof=deriveGeneric(spec,generic,work-1,deadline);
            charged=proof.work()+1;
            if(proof.term()==null) return new Candidate(charged==work?"SEARCH_CAP":
                remaining(deadline)==0?"PRE_VERIFIER_WALL":"OPEN_GENERALIZATION",charged,receipts);
            if(remaining(deadline)==0) return new Candidate("PRE_VERIFIER_WALL",charged,receipts);
            if(generic.equals(goal)) term=proof.term();
            else {
                var auxiliary=submit(path.resolve("auxiliary"),spec,List.of(),"acquiredAux",generic,proof.term(),verifier,remaining(deadline));
                receipts.add(auxiliary);
                if(!auxiliary.verified()) return new Candidate(classifyAudit(auxiliary,deadline),charged,receipts);
                context.add(certified("acquiredAux",generic,proof.term(),auxiliary));
                if(charged==work) return new Candidate("SEARCH_CAP",charged,receipts);
                String lhs="(acquiredAux "+l.args().getFirst().lean()+" "+l.args().getLast().lean()+")";
                if(l.args().getLast().equals(r.args().getLast())) {
                    term=binders(goal,lhs);charged++;
                } else {
                    var pathProof=new Congruence(goal.premises(),work-charged,deadline);
                    try {
                        var connector=pathProof.solve(l.args().getLast(),r.args().getLast());
                        charged+=pathProof.work;
                        if(connector==null) return new Candidate("OPEN_BINDING",charged,receipts);
                        term=binders(goal,trans(lhs,"(congrArg ("+r.name()+" "+r.args().getFirst().lean()+") "+connector+")"));
                    } catch(Limit stop) {
                        return new Candidate(stop.getMessage(),charged+pathProof.work,receipts);
                    }
                }
            }
        } else {
            var engine=new Congruence(goal.premises(),work,deadline);
            String certificate;
            try { certificate=engine.solve(goal.conclusion().left(),goal.conclusion().right()); }
            catch(Limit stop) { return new Candidate(stop.getMessage(),engine.work,receipts); }
            charged=engine.work;
            if(certificate==null) return new Candidate("OPEN_BINDING",charged,receipts);
            term=binders(goal,certificate);
        }
        if(remaining(deadline)==0) return new Candidate("PRE_VERIFIER_WALL",charged,receipts);
        var result=submit(path.resolve("procedure"),spec,context,"procedureResult",goal,term,verifier,remaining(deadline));
        receipts.add(result);
        return new Candidate(result.verified()&&remaining(deadline)>0?"VERIFIED":classifyAudit(result,deadline),charged,receipts);
    }

    private static String classifyAudit(Receipt r,long deadline) {
        if(remaining(deadline)==0||r.audit().decision().reason().contains("timeout")) return "VERIFICATION_CAP";
        return r.audit().decision().status().name();
    }

    private static String binders(Goal goal,String expression) {
        var names=new ArrayList<>(environment(goal.binders()).keySet());
        for(int i=0;i<goal.premises().size();i++) names.add("prem"+i);
        return names.isEmpty()?expression:"fun "+String.join(" ",names)+" => "+expression;
    }

    private static String trans(String a,String b) { return "(Eq.trans "+a+" "+b+")"; }

    private static final class Limit extends RuntimeException {
        Limit(String reason) { super(reason); }
    }

    /** Congruence closure restricted to encountered typed subterms. All edges keep their proof term. */
    private static final class Congruence {
        final List<Eq> premises;
        final int cap;
        final long deadline;
        final Map<Term,List<Link>> adjacency=new LinkedHashMap<>();
        int work;

        Congruence(List<Eq> premises,int cap,long deadline) {
            this.premises=premises;this.cap=cap;this.deadline=deadline;
        }

        void charge() {
            if(work>=cap) throw new Limit("SEARCH_CAP");
            if(remaining(deadline)==0) throw new Limit("PRE_VERIFIER_WALL");
            work++;
        }

        String solve(Term left,Term right) {
            register(left);register(right);
            for(int i=0;i<premises.size();i++) {
                var eq=premises.get(i);
                register(eq.left());register(eq.right());
                add(eq.left(),eq.right(),"prem"+i);
            }
            var terms=List.copyOf(adjacency.keySet());
            for(int round=0;round<terms.size();round++) {
                var direct=path(left,right);
                if(direct!=null) return direct;
                boolean changed=false;
                for(int i=0;i<terms.size();i++) for(int j=i+1;j<terms.size();j++) {
                    charge();
                    var a=terms.get(i);var b=terms.get(j);
                    if(a.args().isEmpty()||!a.name().equals(b.name())||a.args().size()!=b.args().size()||path(a,b)!=null) continue;
                    var proof=congruent(a,b);
                    if(proof!=null) { add(a,b,proof);changed=true; }
                }
                if(!changed) break;
            }
            return null;
        }

        private void register(Term term) {
            if(adjacency.putIfAbsent(term,new ArrayList<>())==null) {
                charge();
                for(var child:term.args()) register(child);
            }
        }

        private void add(Term from,Term to,String proof) {
            charge();
            adjacency.get(from).add(new Link(to,proof));
            adjacency.get(to).add(new Link(from,"(Eq.symm "+proof+")"));
        }

        private String path(Term from,Term to) {
            if(from.equals(to)) { charge();return "(Eq.refl "+from.lean()+")"; }
            var queue=new ArrayDeque<Link>();
            var seen=new HashSet<Term>();
            queue.add(new Link(from,null));seen.add(from);
            while(!queue.isEmpty()) {
                var prefix=queue.remove();
                for(var edge:adjacency.get(prefix.to())) {
                    charge();
                    if(!seen.add(edge.to())) continue;
                    var proof=prefix.proof()==null?edge.proof():trans(prefix.proof(),edge.proof());
                    if(edge.to().equals(to)) return proof;
                    queue.add(new Link(edge.to(),proof));
                }
            }
            return null;
        }

        private String congruent(Term from,Term to) {
            var args=new ArrayList<>(from.args());
            String result=null;
            for(int i=0;i<args.size();i++) {
                var current=args.get(i);var target=to.args().get(i);
                if(current.equals(target)) continue;
                var child=path(current,target);
                if(child==null) return null;
                args.set(i,t("hole028"));
                var step="(congrArg (fun hole028 => "+new Term(from.name(),args).lean()+") "+child+")";
                args.set(i,target);
                result=result==null?step:trans(result,step);
            }
            return result;
        }
    }

    private record Control(boolean solved,int work,long verification,List<String> sources) {}
    private record Search(int work,boolean solved,long verification,List<String> sources) {}
    private record SearchNode(State state,int depth) {}

    private static Control control(Path dir,Target target,int cap,long deadline,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        long firstEnd=start+(deadline-start)/2;
        var direct=LandmarkProof024.proveBounded(dir.resolve("direct"),target.program().spec(),target.goal(),List.of(),
            verifier,firstEnd,cap/2);
        int charged=direct.ruleTests()+direct.expanded()+direct.inductions();
        var paths=new ArrayList<String>();
        if(direct.source()!=null) paths.add(direct.source());
        if(direct.fact()!=null) return new Control(true,charged,direct.verificationNanos(),paths);
        var interactive=interactive(dir,target,verifier,deadline,cap-charged);
        paths.addAll(interactive.sources());
        return new Control(interactive.solved(),charged+interactive.work(),direct.verificationNanos()+interactive.verification(),paths);
    }

    private static long remaining(long deadline) {
        return Math.max(0,(deadline-System.nanoTime())/1_000_000L);
    }

    private static void verificationProbe(Path path,LeanVerifier verifier) throws Exception {
        Files.createDirectory(path);
        var p=scoped(new ScopedProfile("scope-donor","arithmetic","plus","U.s",t("U.s",t("a"))));
        var results=new ArrayList<Receipt>();
        for(int i:List.of(100,3200))
            results.add(submit(path.resolve("wall-"+i),p.spec(),List.of(),"donor",p.goals().get(2),scopeReference(2),verifier,i));
        Storage015.commit(path.resolve("probes.json"),results);
    }

    private static void writeGate(Path out,List<Trial> rows,Map<String,Boolean> feasibility,
                                  Map<String,Selection> configs) throws Exception {
        var byFamily=new LinkedHashMap<String,Object>();
        boolean benchmark=true,opportunity=true;
        for(var f:FAMILIES) {
            var base=rows.stream().filter(r->r.family().equals(f)&&r.arm().equals("withheld")).toList();
            var forced=rows.stream().filter(r->r.family().equals(f)&&r.arm().equals("forced")&&r.wallCap()==WALL).toList();
            var automatic=rows.stream().filter(r->r.family().equals(f)&&r.arm().equals("automatic")).toList();
            int baseCount=(int)base.stream().filter(Trial::solved).count();
            int forcedCount=(int)forced.stream().filter(Trial::solved).count();
            var gains=new LinkedHashSet<String>();
            for(int i=0;i<base.size();i++) if(!base.get(i).solved()&&forced.get(i).solved()) gains.add(forced.get(i).program());
            double control=(double)baseCount/base.size();
            boolean h=control>=.25&&control<=.75&&base.stream().allMatch(r->feasibility.get(r.program()+"-"+r.slot()));
            boolean l=forcedCount-baseCount>=2&&gains.size()>=2;
            benchmark&=h&&configs.get(f).tuningQualified();opportunity&=l;
            byFamily.put(f,Map.of("targets",base.size(),"withheld",baseCount,"forced",forcedCount,
                "automatic",automatic.stream().filter(Trial::solved).count(),"gainPrograms",gains,"headroom",h,"leverage",l,
                "tuningQualified",configs.get(f).tuningQualified()));
            System.out.printf("%s control %d/%d, forced %d, automatic %d, gain programs %s%n",f,baseCount,base.size(),
                forcedCount,automatic.stream().filter(Trial::solved).count(),gains);
        }
        Storage015.commit(out.resolve("gate.json"),Map.of("benchmarkQualified",benchmark,
            "opportunityQualified",benchmark&&opportunity,"perFamily",byFamily,"acquisitionReopened",false,"trainingOpened",false,
            "elapsedStudyDecision",benchmark&&opportunity?"QUALIFIED_CALIBRATION_ONLY":"RECONSIDER_ENVIRONMENT_OR_LANGUAGE"));
    }

    private static Search interactive(Path path,Target t,LeanVerifier verifier,long deadline,int cap) throws Exception {
        var env=new AgentEnvironment021(t.program().spec(),t.goal(),List.of());
        var queue=new ArrayDeque<SearchNode>();
        queue.add(new SearchNode(env.checkpoint(),0));
        var seen=new HashSet<String>();
        var audits=new ArrayList<String>();
        int work=0;
        long verification=0;
        while(!queue.isEmpty()&&work<cap&&System.nanoTime()<deadline) {
            var node=queue.remove();
            work++;
            if(node.depth()>=12||!seen.add(node.state().pending().toString())) continue;
            env.restore(node.state());
            for(var action:actions(env)) {
                if(work>=cap||System.nanoTime()>=deadline) break;
                env.restore(node.state());
                var transition=env.stepBounded(action,cap-work);
                work+=transition.work();
                if(!transition.admitted()) continue;
                if(!transition.complete()) {
                    queue.add(new SearchNode(env.checkpoint(),node.depth()+1));
                    continue;
                }
                long start=System.nanoTime();
                long ms=remaining(deadline);
                if(ms<1) break;
                Path terminal=path.resolve("terminal-"+audits.size());
                var audit=submit(terminal,env.spec(),List.of(),"calibrationResult",t.goal(),env.certificate(),verifier,ms);
                verification+=System.nanoTime()-start;
                audits.add(terminal.resolve("Candidate.lean").toString());
                if(audit.verified()&&System.nanoTime()<=deadline)
                    return new Search(work,true,verification,audits);
            }
        }
        return new Search(work,false,verification,audits);
    }

    private static List<Action> actions(AgentEnvironment021 env) {
        var result=new LinkedHashSet<Action>();
        var goal=env.focus();
        if(goal.witness()!=null) {
            result.addAll(AgentSearch021.symbolic(env));
            return List.copyOf(result);
        }
        for(var legal:env.legalActions())
            if(legal.kind()==Kind.THEOREM)
                legal.slots().forEach(slot->result.add(Action.simple(Kind.THEOREM,slot)));
        for(var premise:goal.hypotheses()) {
            var e=premise.conclusion();
            if(e.left().equals(goal.equation().left())) result.add(new Action(Kind.BRIDGE,0,e.right(),null));
            if(e.right().equals(goal.equation().left())) result.add(new Action(Kind.BRIDGE,0,e.left(),null));
        }
        result.add(Action.simple(Kind.NORMALIZE,0));
        for(var legal:env.legalActions())
            if(legal.kind()==Kind.INDUCT||legal.kind()==Kind.GENERALIZE)
                legal.slots().forEach(slot->result.add(Action.simple(legal.kind(),slot)));
        return List.copyOf(result);
    }

    private OpportunityBench028() {}
}
