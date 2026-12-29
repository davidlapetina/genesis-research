package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Territory018.*;
import static genesis.Induction019.Fact;

/** Composes candidate DAGs and replays audited theorem withholding under a fixed allowance. */
final class Counterfactual020 {
    record Candidate(String mechanism,Goal goal,String first,String second) {}
    record Intervention(String disposition,List<String> withheld,List<String> retained,Repair019.Proof teacher,
                        LeanVerifier.Checked lemmaReceipt,Repair019.Proof reduced,Repair019.Proof restored,
                        ProofWire019.Input state,Goal proposedRepair,long millis) {}
    private record Pair(List<Sort> scope,Eq first,Eq second) {}

    static List<Candidate> combine(Spec spec,List<Fact> library,long seed,int limit) {
        var pool=new LinkedHashMap<String,Candidate>();
        var random=new Random(seed);
        var scheduled=new ArrayList<>(library);
        java.util.Collections.shuffle(scheduled,random);
        for(var a:scheduled) for(var b:scheduled) {
            if(a.id().compareTo(b.id())>=0 || !a.goal().premises().isEmpty() || !b.goal().premises().isEmpty()) continue;
            var pair=align(a.goal(),b.goal());
            if(pair.scope().size()>4) continue;
            var p=pair.first();
            var q=pair.second();
            int before=pool.size();
            for(var settings:List.of(List.of(p,q),List.of(q,p),List.of(new Eq(p.right(),p.left()),q),
                List.of(new Eq(q.right(),q.left()),p))) {
                var left=settings.get(0); var right=settings.get(1);
                var crossed=replaceSubterm(left.right(),right.left(),right.right(),false);
                if(crossed!=null && !crossed.equals(left.right())) {
                    append(pool,"COUPLED_REWRITES",spec,pair.scope(),new Eq(left.left(),crossed),a,b);
                    break;
                }
            }
            var types=environment(pair.scope());
            var s=spec.sort(p.left(),types);
            var t=spec.sort(q.left(),types);
            var compatible=spec.ops().stream().filter(o->!o.constructor() && o.in().equals(List.of(s,t))).toList();
            if(!compatible.isEmpty()) {
                var op=compatible.get(random.nextInt(compatible.size()));
                append(pool,"CONGRUENCE_JOIN",spec,pair.scope(),
                    new Eq(t(op.name(),p.left(),q.left()),t(op.name(),p.right(),q.right())),a,b);
            }
            if(pool.size()>limit*4 || (before==pool.size() && scheduled.size()<2)) break;
        }
        var result=new ArrayList<>(pool.values());
        result.sort(java.util.Comparator.comparingInt(c->c.goal().conclusion().size()));
        var chosen=new ArrayList<Candidate>();
        for(var mode:List.of("COUPLED_REWRITES","CONGRUENCE_JOIN"))
            result.stream().filter(c->c.mechanism().equals(mode)).limit(limit/2).forEach(chosen::add);
        for(var c:result) {
            if(chosen.size()==limit) break;
            if(!chosen.contains(c)) chosen.add(c);
        }
        return List.copyOf(chosen);
    }
    private static void append(Map<String,Candidate> candidates,String mechanism,Spec spec,List<Sort> vars,Eq goal,Fact first,Fact second) {
        if(goal.left().equals(goal.right()) || goal.size()>42 || goal.size()<9) return;
        var used=environment(vars).entrySet().stream().filter(e->goal.left().contains(e.getKey())||goal.right().contains(e.getKey())).toList();
        if(used.size()<2) return;
        var substitution=new LinkedHashMap<String,Term>();
        for(var e:used) substitution.put(e.getKey(),t("x"+substitution.size()));
        var rebind=new Goal(used.stream().map(Map.Entry::getValue).toList(),null,List.of(),
            new Eq(substitute(goal.left(),substitution),substitute(goal.right(),substitution)));
        spec.check(rebind);
        var key=Lineage019.canonical(rebind);
        if(key.equals(Lineage019.canonical(first.goal()))||key.equals(Lineage019.canonical(second.goal()))) return;
        candidates.putIfAbsent(key,new Candidate(mechanism,rebind,first.id(),second.id()));
    }
    private static Pair align(Goal one,Goal other) {
        var vars=new ArrayList<>(one.binders());
        int[] used=new int[vars.size()];
        var bound=new LinkedHashMap<String,Term>();
        for(int i=0;i<other.binders().size();i++) {
            var sort=other.binders().get(i);
            int j=0;
            while(j<used.length && (vars.get(j)!=sort || used[j]!=0)) j++;
            if(j==used.length) { j=vars.size(); vars.add(sort); }
            else used[j]=1;
            bound.put("x"+i,t("x"+j));
        }
        return new Pair(List.copyOf(vars),one.conclusion(),new Eq(substitute(other.conclusion().left(),bound),
            substitute(other.conclusion().right(),bound)));
    }
    private static Term replaceSubterm(Term term,Term from,Term to,boolean descend) {
        if(descend && term.equals(from)) return to;
        var children=new ArrayList<>(term.args());
        for(int i=0;i<children.size();i++) {
            var changed=replaceSubterm(children.get(i),from,to,true);
            if(changed!=null) {
                children.set(i,changed);
                return new Term(term.name(),children);
            }
        }
        return null;
    }

    static Intervention replay(Path folder,Spec spec,Candidate item,List<Fact> library,LeanVerifier verifier) throws Exception {
        Files.createDirectories(folder);
        var file=folder.resolve("episode.json");
        if(Files.exists(file)) {
            var saved=JsonFiles.JSON.readValue(file.toFile(),Intervention.class);
            authenticate(saved);
            return saved;
        }
        long start=System.nanoTime();
        var teacher=Repair019.proof(folder,spec,item.goal(),verifier,library,Repair019.CAP,false);
        var audited=teacher.dependencies();
        var selected=library.stream().filter(f->audited.contains(f.id()) && List.of(item.first(),item.second()).contains(f.id()))
            .max(java.util.Comparator.comparingInt(f->f.goal().conclusion().size()));
        if(teacher.fact()==null || selected.isEmpty() || audited.stream().distinct().count()<2)
            return commit(file,new Intervention(teacher.fact()==null?"NO_TEACHER":"NO_COMPOSED_DEPENDENCY",List.of(),
                List.of(),teacher,null,null,null,null,null,millis(start)));
        var lemma=selected.orElseThrow();
        var withheld=library.stream().filter(f->f.id().equals(lemma.id()) ||
            f.declaration().recorded().dependencies().contains(lemma.id())).map(Fact::id).toList();
        var reduced=library.stream().filter(f->!withheld.contains(f.id())).toList();
        var reducedProof=Repair019.proof(folder,spec,item.goal(),verifier,reduced,Repair019.CAP,false);
        if(reducedProof.fact()!=null) return commit(file,new Intervention("DEPENDENCY_WITHOUT_NECESSITY",withheld,
            reduced.stream().map(Fact::id).toList(),teacher,null,reducedProof,null,null,null,millis(start)));
        var context=new ArrayList<>(spec.basis());
        for(var ancestor:library) if(lemma.declaration().recorded().dependencies().contains(ancestor.id()))
            context.add(ancestor.declaration());
        var standalone=Native015.check(verifier,folder.resolve("withheld-lemma"),context,List.of(lemma.declaration()),4000);
        var restored=Repair019.proof(folder,spec,item.goal(),verifier,library,Repair019.CAP,false);
        String status=restored.fact()==null||!restored.dependencies().contains(lemma.id())?"RESTORATION_DID_NOT_QUALIFY":
            reducedProof.status().equals("UNRESOLVED")||reducedProof.status().equals("RESOURCE_EXHAUSTED")?"USEFUL":"INDETERMINATE_REDUCED";
        var snapshot=new Induction019.Answer(null,reducedProof.branches(),reducedProof.work(),0,reducedProof.exhausted());
        var wire=status.equals("USEFUL")?ProofWire019.encode(spec,snapshot,reduced,List.of()):null;
        return commit(file,new Intervention(status,withheld,reduced.stream().map(Fact::id).toList(),
            teacher,standalone,reducedProof,restored,wire,lemma.goal(),millis(start)));
    }
    private static void authenticate(Intervention e) throws Exception {
        for(var p:new Repair019.Proof[]{e.teacher(),e.reduced(),e.restored()})
            if(p!=null && p.audit()!=null) Factory012.check(Path.of(p.source()),p.audit().sourceSha256());
    }
    private static Intervention commit(Path path,Intervention e) throws Exception {
        Storage015.commit(path,e);
        return e;
    }
    private static long millis(long start) { return (System.nanoTime()-start)/1_000_000L; }
    private Counterfactual020() {}
}
