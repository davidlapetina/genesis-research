package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static genesis.Typed.*;

public final class V055Bridge {
    record Plan(int version,List<String> sources,int capPerSource,String selection,int typedProofWork,int guidedSteps,
                int nativeSubmissionsPerGoalPerCondition,String policy,String scope) {}
    record Result(String source,int state,int group,boolean assisted,String method,int modelActions,
                  int proofSteps,long nanos,String outcome,String root,boolean earlierKnowledge) {}

    public static void main(String[] args) throws Exception {
        Path config = Path.of(args[0]), output = Path.of(args[1]), learner = Path.of(args[2]), model = Path.of(args[3]);
        var rule = JsonFiles.JSON.readValue(config.toFile(),Plan.class);
        if (rule.version()!=1 || rule.nativeSubmissionsPerGoalPerCondition()!=1 || rule.capPerSource()>4
            || rule.typedProofWork()!=192 || rule.guidedSteps()!=5) throw new IllegalArgumentException("Unregistered bridge budget");
        Files.createDirectory(output);
        Files.copy(config,output.resolve("plan.json"));
        var modelInfo=JsonFiles.JSON.readTree(model.resolve("frozen.json").toFile());
        Curriculum.require(modelInfo.required("learner").asText().equals(Curriculum.sha(learner))
            && modelInfo.required("typed").asText().equals(Curriculum.sha(model.resolve("typed.weights"))),"Frozen bridge weights changed");
        var process = new ProcessBuilder("java","-Xmx256m","-jar",learner.toAbsolutePath().toString(),"curriculum-score",
            model.toAbsolutePath().toString()).redirectError(output.resolve("scorer.log").toFile()).start();
        var rows = new ArrayList<Result>();
        var enrollment = new ArrayList<Object>();
        int serial=0;
        var verifier = new LeanVerifier(LeanVerifier.executable(),Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")),Config.defaults(0));
        try (var send=process.outputWriter(); var receive=process.inputReader()) {
            for (String source : rule.sources()) {
                var history=JsonFiles.JSON.readValue(Path.of(source).toFile(),TypedStudy.Study.class);
                int seen=0, empty=0, eligible=0;
                for (int i=0;i<history.states().size() && eligible<rule.capPerSource();i++) {
                    var state=history.states().get(i);
                    if (!(state.phase().equals("property") || state.phase().equals("property-followup"))) continue;
                    seen++;
                    var offer=state.offers().stream().filter(o -> o.admissible() && o.proposal().shape() instanceof Claim).findFirst();
                    if (offer.isEmpty()) { empty++; continue; }
                    eligible++;
                    var statement=((Claim) offer.get().proposal().shape()).statement();
                    var declarations=state.context().stream().map(TypedStudy.Admission::declaration).toList();
                    var available=new Context(declarations);
                    var context=state.context().stream().map(a -> {
                        var d=a.declaration();
                        return new LeanVerifier.Declaration("Genesis."+d.name(),d.kind(),Concept.lean(d),a.audit());
                    }).toList();
                    var both=new ArrayList<LeanVerifier.Declaration>();
                    var pending=new ArrayList<Result>();
                    for(boolean assisted:List.of(false,true)) {
                        long t=System.nanoTime();
                        int letters=0;
                        Proof partialProof=null;
                        Statement residual=statement;
                        if (assisted && statement.relation()==0) {
                            var task=new CurriculumWorld.Task("bridge-"+serial,history.family(),statement.sorts(),statement.premises(),
                                statement.goal(),rule.guidedSteps());
                            var env=new CurriculumWorld(available);
                            var live=env.initial(task);
                            var actionsTaken=new ArrayList<CurriculumWorld.Action>();
                            while(live.remaining()>0 && !live.current().equals(task.goal().right())) {
                                var actions=env.offer(task,live);
                                if(actions.isEmpty() || actions.size()>8)break;
                                var graph=CurriculumGraph.make(task,available,live,actions);
                                send.write(JsonFiles.JSON.writeValueAsString(Map.of("method","typed","input",graph)));
                                send.newLine();send.flush();
                                String reply=receive.readLine();
                                if(reply==null)throw new IOException("Bridge model stopped");
                                int choice=JsonFiles.JSON.readTree(reply).required("action").asInt();
                                Curriculum.require(choice>=0 && choice<actions.size(),"Invalid guided action");
                                var action=actions.get(choice);
                                actionsTaken.add(action);
                                live=env.advance(live,action);
                            }
                            letters=actionsTaken.size();
                            if(letters>0){
                                partialProof=CurriculumWorld.proof(actionsTaken);
                                residual=new Statement(statement.sorts(),new Equality(live.current(),statement.goal().right()),statement.premises(),0);
                            }
                        }
                        var result=new TypedProofSearch(available,rule.typedProofWork()-letters,()->false,true).prove(residual);
                        long elapsed=System.nanoTime()-t;
                        Proof proof=result.proof()==null?null:partialProof==null?result.proof():new Chain(partialProof,result.proof());
                        String root="";
                        if(proof!=null) {
                            var candidate=new Concept.Proposal(9_000_000+serial*2+(assisted?1:0),new Claim(statement,proof),List.of());
                            root="Genesis."+candidate.name();
                            both.add(new LeanVerifier.Declaration(root,"theorem",Concept.lean(candidate),null));
                        }
                        pending.add(new Result(source,i,history.family(),assisted,result.method(),letters,letters+result.steps(),
                            elapsed,proof==null?"UNRESOLVED":"VERIFIED",root,!Typed.proofReferences(proof).isEmpty()));
                    }
                    var checked=verifier.checkExercises(output.resolve("goal-"+serial),context,both,8000);
                    JsonFiles.write(output.resolve("goal-"+serial+".json"),checked);
                    rows.addAll(pending);
                    serial++;
                }
                enrollment.add(Map.of("source",source,"enrolled",seen,"empty",empty,"executed",eligible));
            }
        } finally {
            if(!process.waitFor(5,TimeUnit.SECONDS))process.destroyForcibly();
        }
        JsonFiles.write(output.resolve("results.json"),Map.of("results",rows,"enrollment",enrollment,"promotion",false,
            "model",Curriculum.sha(model.resolve("frozen.json"))));
    }

}
