package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Induction019.Fact;
import static genesis.Repair019.*;
import static genesis.Territory018.*;

/** Replays audited dependencies without feeding evaluation outcomes back into acquisition. */
final class RepairAudit019 {
    record Ablation(List<String> removed,String status,List<String> used,int work,String source) {}
    record Diagnostic(String lineage,int slot,Ablation all,Ablation combined,List<Ablation> individual,
                      Ablation allUsedWithheld,List<Ablation> componentRepairs) {}
    record WireExample(String lineage,String partition,int slot,String outcome,ProofWire019.Input input,List<String> usedLater) {}
    record Countermodel(String lineage,int target,int proposal,Theory018.Resolution result) {}
    record Separation(String territory,int left,int right,Theory018.Resolution result) {}

    public static void main(String[] args) throws Exception {
        run(Path.of(args[0]).toRealPath());
    }

    static void run(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("diagnostics"));
        if(Files.exists(path.resolve("replays-full.json")) && Files.exists(path.resolve("wire.json"))) return;
        var verifier=ObservationStudy.verifier();
        var rows=List.of(JsonFiles.JSON.readValue(root.resolve("outcomes.json").toFile(),Row[].class));
        var libraries=new LinkedHashMap<String,LinkedHashMap<String,Fact>>();
        var replay=new ArrayList<Diagnostic>();
        var wire=new ArrayList<WireExample>();
        for(var row:rows) {
            if(!row.arm().equals("persistent")) continue;
            var spec=Lineage019.spec(row.track().territory(),row.track().program());
            var library=libraries.computeIfAbsent(row.track().id(),k->new LinkedHashMap<>());
            var original=row.episode();
            var history=new ArrayList<ProofWire019.Attempt>();
            original.interventions().forEach(x->history.add(new ProofWire019.Attempt(x.proposal().diagnosis(),
                x.proposal().intervention(),x.proposal().branch(),x.proof()!=null?x.proof().status():
                x.screening()!=null?x.screening().status():"CHANGE_INDUCTION_ORDER")));
            var later=rows.stream().filter(r->r.arm().equals("persistent") && r.track().id().equals(row.track().id()) &&
                r.slot()>row.slot()).flatMap(r->r.episode().priorUsed().stream()).distinct().toList();
            var found=new ArrayList<String>();
            var last=original.last()==null?original.first():original.last();
            if(last.fact()!=null) found.add(last.fact().id());
            for(var i:original.interventions()) if(i.proof()!=null&&i.proof().fact()!=null) found.add(i.proof().fact().id());
            if(!history.isEmpty() || !original.first().status().equals("VERIFIED")) {
                var focused=new Induction019.Answer(null,original.first().branches(),original.first().work(),0,original.first().exhausted());
                var encoded=ProofWire019.encode(spec,focused,List.copyOf(library.values()),history);
                wire.add(new WireExample(row.track().id(),row.track().partition(),row.slot(),original.outcome(),encoded,
                    found.stream().filter(later::contains).toList()));
            }
            // An uncommitted same-goal repair is available for this proof, as it was during the original retry.
            for(var i:original.interventions())
                if(i.proof()!=null&&i.proof().fact()!=null) add(library,i.proof().fact());
            if(!original.priorUsed().isEmpty() && row.track().partition().equals("validation")) {
                var docket=Files.createDirectories(path.resolve(row.track().id()+"-"+row.slot()));
                var all=trial(docket,spec,original,library,verifier,List.of());
                var both=trial(docket,spec,original,library,verifier,original.priorUsed());
                var one=new ArrayList<Ablation>();
                for(var remove:original.priorUsed()) one.add(trial(docket,spec,original,library,verifier,List.of(remove)));
                var used=new ArrayList<>(original.priorUsed());
                used.addAll(original.repairUsed());
                var removed=original.repairUsed().isEmpty()?both:trial(docket,spec,original,library,verifier,used);
                var repairs=new ArrayList<Ablation>();
                for(var remove:original.repairUsed()) repairs.add(trial(docket,spec,original,library,verifier,List.of(remove)));
                replay.add(new Diagnostic(row.track().id(),row.slot(),all,both,List.copyOf(one),removed,List.copyOf(repairs)));
            }
            if(last.fact()!=null) add(library,last.fact());
        }
        Storage015.commit(path.resolve("replays-full.json"),replay);
        if(!Files.exists(path.resolve("wire.json")))
            Storage015.commit(path.resolve("wire.json"),Map.of("trainingAuthorized",false,"examples",wire));
    }

    static void countermodels(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("countermodel-diagnostic"));
        if(Files.exists(path.resolve("results.json"))) return;
        var verifier=ObservationStudy.verifier();
        var rows=List.of(JsonFiles.JSON.readValue(root.resolve("outcomes.json").toFile(),Row[].class));
        var result=new ArrayList<Countermodel>();
        var selected=new java.util.HashMap<String,Integer>();
        for(var row:rows) {
            if(!row.track().partition().equals("validation") || !row.arm().equals("critic-withheld")) continue;
            var id=row.track().id();
            for(int i=0;i<row.episode().interventions().size();i++) {
                if(selected.getOrDefault(id,0)>=2) break;
                var p=row.episode().interventions().get(i);
                if(p.screening()==null || !p.screening().status().equals("FINITE_COUNTEREXAMPLE")) continue;
                var spec=Lineage019.spec(row.track().territory(),row.track().program());
                var docket=path.resolve(id+"-"+row.slot()+"-"+i);
                var observation=Theory018.research(spec,p.proposal().candidate(),docket,verifier,new ArrayList<>(),"direct",false,190043);
                result.add(new Countermodel(id,row.slot(),i,observation));
                selected.merge(id,1,Integer::sum);
            }
        }
        Storage015.commit(path.resolve("results.json"),result);
    }

    static void separateLineages(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("definition-distinction"));
        if(Files.exists(path.resolve("results.json"))) return;
        var verifier=ObservationStudy.verifier();
        var results=new ArrayList<Separation>();
        for(var territory:Lineage019.TERRITORIES) for(int a=0;a<4;a++) for(int b=a+1;b<4;b++) {
            var base=Territory018.spec(territory);
            var ops=new ArrayList<>(base.ops());
            var basis=new ArrayList<>(base.basis());
            var rules=new ArrayList<>(base.rules());
            var variants=List.of(Lineage019.spec(territory,a),Lineage019.spec(territory,b));
            for(int i=0;i<2;i++) {
                var name=i==0?"leftOperation":"rightOperation";
                var spec=variants.get(i);
                var op=spec.lookup(Lineage019.OP);
                ops.add(new Op(name,op.out(),op.in(),false));
                var declaration=spec.basis().stream().filter(d->d.name().equals("Genesis."+Lineage019.OP)).findFirst().orElseThrow();
                basis.add(new LeanVerifier.Declaration("Genesis."+name,"definition",
                    declaration.source().replace("def "+Lineage019.OP+" ", "def "+name+" "),null));
                spec.rules().subList(base.rules().size(),spec.rules().size())
                    .forEach(r->rules.add(new Rule(rename(r.lhs(),name),rename(r.rhs(),name))));
            }
            var spec=new Spec(territory,base.focus(),List.copyOf(ops),List.copyOf(basis),List.copyOf(rules));
            var goal=new Goal(variants.getFirst().lookup(Lineage019.OP).in(),null,List.of(),
                new Eq(t("leftOperation",t("x0"),t("x1")),t("rightOperation",t("x0"),t("x1"))));
            var result=Theory018.research(spec,goal,path.resolve(territory+"-"+a+"-"+b),verifier,List.of(),"direct",false,190043);
            results.add(new Separation(territory,a,b,result));
        }
        Storage015.commit(path.resolve("results.json"),results);
    }

    private static Term rename(Term term,String name) {
        return new Term(term.name().equals(Lineage019.OP)?name:term.name(),
            term.args().stream().map(t->rename(t,name)).toList());
    }

    private static Ablation trial(Path path,Territory018.Spec spec,Episode original,Map<String,Fact> library,
                                  LeanVerifier verifier,List<String> remove) throws Exception {
        var kept=library.values().stream().filter(f->!remove.contains(f.id()) &&
            remove.stream().noneMatch(r->f.declaration().recorded().dependencies().contains(r))).toList();
        var verdict=proof(path,spec,original.goal(),verifier,kept,CAP,original.last()!=null);
        return new Ablation(remove,verdict.status(),verdict.dependencies(),verdict.work(),verdict.source());
    }
    private static void add(Map<String,Fact> all,Fact f) {
        all.putIfAbsent(f.id(),f);
    }
    private RepairAudit019() {}
}
