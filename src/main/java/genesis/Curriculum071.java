package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Registered proof-first curriculum. The teaching proof and hidden helper are separate from the observed K trace. */
public final class Curriculum071 {
    static final int SHORT = 320, PILOT_TARGETS = 8, MAX_HELPERS = 5, HELPER_TRIALS = 14;
    record Family(int id, String role, long seed, List<String> lower, List<String> upper, int composition, String plan) {}
    record Target(String key, String skeleton, Statement statement, List<String> operations) {}
    record Descriptor(List<String> carriers, List<String> operationAncestry, List<String> recursion,
                      String targetSyntax, String helperProof, String construction, String compound, int depth,
                      int nontrivialDependencyDepth, String equivalenceEvidence) {}
    record World(Family family, List<TypedStudy.Admission> definitions, List<String> operationKeys,
                 List<Target> unplanted, List<Target> seedCandidates) {}
    record Seal(String engine, String profile, String foundation, String auditor, String nativeBinary,
                Map<Integer,String> worlds, String previousInventory) {}
    record BankAttempt(Target candidate, LemmaFeasibility.Trial proof, String status) {}
    record Pair(int family, String role, String key, String skeleton, Statement target, Statement hidden,
                String helperKey, String helperSkeleton, String status, Descriptor descriptor,
                List<String> removed, List<TypedStudy.Admission> visible, ProofObstacle obstacle,
                LemmaFeasibility.Trial teaching, LemmaFeasibility.Trial without, LemmaFeasibility.Trial portfolio,
                LemmaFeasibility.Trial acquisition, LemmaFeasibility.Trial with, LemmaFeasibility.Trial replay,
                long elapsedNanos) {}
    record Collection(int family, String role, List<BankAttempt> bank, int planned, List<Pair> pairs, long elapsedNanos) {}

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "prepare" -> prepare(Path.of(args[1]), Path.of(args[2]));
            case "collect" -> collect(Path.of(args[1]), Path.of(args[2]), Integer.parseInt(args[3]));
            case "memory" -> CurriculumMemory.run(Path.of(args[1]), Path.of(args[2]), Integer.parseInt(args[3]));
            default -> throw new IllegalArgumentException("Expected prepare, collect, or memory");
        }
    }

    private static void prepare(Path output, Path profile) throws Exception {
        var specs = List.of(read(profile, Family[].class));
        if (specs.size() != 28 || specs.stream().map(Family::id).distinct().count() != 28) throw new IOException("Registered profile has 28 worlds");
        var previous = Path.of("runs/v070-lemma");
        var inventory = previous.resolve("evidence.sha256");
        var expected = LemmaFeasibility.checksums(inventory);
        var previousSeal = previous.resolve("prepared/seal.json");
        LemmaFeasibility.validateSource(previousSeal, expected);
        var history = read(previousSeal, LemmaFeasibility.Seal.class);
        var seen = new TreeSet<>(history.historicalOperationKeys());
        for (int id : history.worlds().keySet()) {
            var file = previous.resolve("prepared/world-" + id + "/world.json");
            LemmaFeasibility.validateSource(file, expected);
            seen.addAll(read(file, LemmaFeasibility.World.class).operations());
        }
        // v0.6.6 final reuses its prepared definitions, so the prior archive covers those operation bodies.
        Files.createDirectory(output);
        Files.copy(profile, output.resolve("profile.json"));
        var worlds = new TreeMap<Integer,String>();
        var verifier = ObservationStudy.verifier();
        for (var family : specs) {
            var dir = Files.createDirectory(output.resolve("world-" + family.id()));
            var corpus = new Corpus(verifier);
            var definitions = new ArrayList<TypedStudy.Admission>();
            define(corpus, definitions, dir, 100, ObservationLineage.carrier(family.lower(), U));
            define(corpus, definitions, dir, 101, ObservationLineage.carrier(family.upper(), 100));
            for (int i = 0; i < ObservationLineage.BASE_OPERATIONS; i++) {
                define(corpus, definitions, dir, 110+i, ObservationLineage.base(new Context(corpus.concepts()),i,family.seed()));
            }
            for (int i : List.of(0, family.composition())) {
                define(corpus, definitions, dir, 120+i, ObservationLineage.compose(new Context(corpus.concepts()),i,family.seed()));
            }
            var context = new Context(corpus.concepts());
            var identity = new ResearchIdentity(context);
            var operations = context.operations.keySet().stream().map(identity::symbol).sorted().toList();
            for (var key : operations) if (!seen.add(key)) throw new IOException("Operation ancestry collision: " + family.id());
            var scopes = List.of(List.of(100), List.of(101), List.of(100,100), List.of(101,101), List.of(100,101),List.of(101,100));
            var seeds = new LinkedHashMap<String,Target>();
            var targets = new LinkedHashMap<String,Target>();
            for (int i = 0; i < scopes.size(); i++) {
                var surface = ObservationFrontier.generate("B", context, scopes.get(i), family.seed() ^ ((long)i<<20),
                    LemmaFeasibility.GENERATION, true);
                JsonFiles.write(dir.resolve("surface-"+i+".json"),surface);
                var ordered = new ArrayList<>(surface.candidates());
                java.util.Collections.shuffle(ordered, new java.util.Random(family.seed() ^ (long)i * 71193));
                for (var row : ordered) {
                    if (!row.status().startsWith("PLAUSIBLE") || row.operations().isEmpty()) continue;
                    var record = new Target(row.key(), row.risk(), row.statement(), row.operations());
                    seeds.putIfAbsent(row.key(),record);
                    if (nodes(record.statement().goal()) >= 5 && row.operations().size() >= 2) targets.putIfAbsent(row.key(),record);
                }
            }
            var unplanted = diverse(targets.values().stream().toList(),4);
            var auxiliary = diverse(seeds.values().stream().filter(t -> unplanted.stream().noneMatch(u -> u.key().equals(t.key()))).toList(), 36);
            var path=dir.resolve("world.json");
            JsonFiles.write(path, new World(family, definitions, operations, unplanted, auxiliary));
            worlds.put(family.id(),Curriculum.sha(path));
        }
        JsonFiles.write(output.resolve("seal.json"), new Seal(Experiment.engineHash(),Curriculum.sha(profile),
            Curriculum.sha(Path.of("lean/Foundation.lean")),Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")),
            verifier.binaryHash(),worlds,Curriculum.sha(inventory)));
    }

    private static List<Target> diverse(List<Target> source, int maximum) {
        var lanes = new LinkedHashMap<String,List<Target>>();
        for(var t : source) {
            var st=t.statement();
            String key=st.sorts().size()+"/"+Math.min(3,t.operations().size())+"/"+(st.goal().left() instanceof Constructor);
            lanes.computeIfAbsent(key,unused->new ArrayList<>()).add(t);
        }
        var result=new ArrayList<Target>();
        var seen=new HashSet<String>();
        int depth=lanes.values().stream().mapToInt(List::size).max().orElse(0);
        for(int i=0;i<depth&&result.size()<maximum;i++) for(var lane:lanes.values()) {
            if(i<lane.size()&&result.size()<maximum&&seen.add(lane.get(i).skeleton())) result.add(lane.get(i));
        }
        return List.copyOf(result);
    }

    private static void collect(Path output, Path prepared, int id) throws Exception {
        var verifier=ObservationStudy.verifier();
        var world=sealedWorld(prepared,id,verifier);
        long start=System.nanoTime();
        Files.createDirectory(output);
        var basis=LemmaFeasibility.restore(world.definitions(), verifier, output.resolve("prefix"));
        var context=new Context(basis.concepts());
        var identity=new ResearchIdentity(context);
        var bank=new ArrayList<BankAttempt>();
        var helpers=new ArrayList<CurriculumCompositions.Helper>();
        var admissions=new ArrayList<TypedStudy.Admission>(world.definitions());
        for(var candidate:world.seedCandidates()) {
            if(bank.size()>=HELPER_TRIALS||helpers.size()>=MAX_HELPERS) break;
            int leaf=9800000+bank.size();
            var branch=basis.forkVerifiedPrefix();
            var proof=LemmaFeasibility.attempt(branch,candidate.statement(),leaf,output.resolve("seed-"+bank.size()),SHORT,
                deadlineMillis(6_000),false).trial();
            String status=proof.status();
            if(proof.proved()) {
                var declaration=branch.concepts().getLast();
                if (trivialProof(((Claim)declaration.shape()).proof())) status="TRIVIAL_CERTIFIED";
                else {
                    admissions.add(new TypedStudy.Admission(declaration,proof.audit().decision()));
                    helpers.add(new CurriculumCompositions.Helper(leaf,candidate.statement(),candidate.key(),proof.strategy()));
                }
            }
            bank.add(new BankAttempt(candidate,proof,status));
        }
        var teacher=LemmaFeasibility.restore(admissions,verifier,output.resolve("teacher-prefix"));
        var templates=CurriculumCompositions.compose(context,helpers,world.family().seed(),PILOT_TARGETS);
        var results=new ArrayList<Pair>();
        for(var item:templates) {
            var dir=Files.createDirectory(output.resolve("example-"+results.size()));
            var paired=pair(dir,world,verifier,teacher,admissions,identity,item);
            JsonFiles.write(dir.resolve("pair.json"),paired);
            results.add(paired);
        }
        JsonFiles.write(output.resolve("collection.json"),new Collection(id,world.family().role(),bank,templates.size(),results,System.nanoTime()-start));
    }

    private static Pair pair(Path dir, World world, LeanVerifier verifier, Corpus teacher,
                             List<TypedStudy.Admission> source, ResearchIdentity identity, CurriculumCompositions.Template plan) throws Exception {
        long start=System.nanoTime();
        var goal=plan.target();
        var lemma=plan.hidden();
        String key=identity.target(goal);
        var teaching=certify(teacher.forkVerifiedPrefix(),goal,plan.proof(),9890000,dir.resolve("teaching"),"composite-"+plan.mechanism(),0,0);
        var removal=new TreeSet<String>();
        var visible=new ArrayList<TypedStudy.Admission>(source);
        ProofObstacle obstacle=null;
        LemmaFeasibility.Trial without=null, portfolio=null, acquisition=null, with=null, replay=null;
        String status="TEACHING_"+teaching.status();
        if (teaching.proved() && LemmaFeasibility.uses(teaching,lemma.id())
            && (plan.peer()==null || LemmaFeasibility.uses(teaching,plan.peer().id()))) {
            var taught=new Concept.Proposal(9890000,new Claim(goal,plan.proof()),List.of());
            visible.add(new TypedStudy.Admission(taught,teaching.audit().decision()));
            removal.addAll(LemmaFeasibility.reverseClosure(visible,"Genesis.c"+lemma.id()));
            visible.removeIf(entry->removal.contains("Genesis."+entry.declaration().name()));
            if (!removal.contains("Genesis.c9890000")) throw new IOException("Hidden dependency failed closure");
            var corpus=LemmaFeasibility.restore(visible,verifier,dir.resolve("withheld-prefix"));
            var context=new Context(corpus.concepts());
            long until=deadlineMillis(9_000);
            var initial=LemmaFeasibility.attempt(corpus,goal,LemmaFeasibility.TARGET_ID,dir.resolve("without"),SHORT,until,true);
            without=initial.trial();
            obstacle=ProofObstacle.from(context,goal,initial.result(),initial.events(),SHORT);
            if(!without.proved()) portfolio=portfolio(corpus,goal,dir.resolve("without-portfolio"),SHORT,until);
            var branch=corpus.forkVerifiedPrefix();
            acquisition=LemmaFeasibility.attempt(branch,lemma.statement(),LemmaFeasibility.LEMMA_ID,dir.resolve("lemma"),SHORT,until,false).trial();
            status="ACQUISITION_"+acquisition.status();
            if(acquisition.proved()) {
                with=LemmaFeasibility.attempt(branch,goal,LemmaFeasibility.TARGET_ID,dir.resolve("with"),SHORT,until,false).trial();
                status=LemmaFeasibility.usefulness(without,with,LemmaFeasibility.LEMMA_ID);
                if(LemmaFeasibility.isUseful(status)) {
                    var second=corpus.forkVerifiedPrefix();
                    var again=LemmaFeasibility.attempt(second,lemma.statement(),LemmaFeasibility.LEMMA_ID,dir.resolve("replay-lemma"),
                        SHORT,deadlineMillis(5_000),false).trial();
                    if(again.proved()) replay=LemmaFeasibility.attempt(second,goal,LemmaFeasibility.TARGET_ID,dir.resolve("replay-target"),
                        SHORT,deadlineMillis(5_000),false).trial();
                    if(!LemmaFeasibility.uses(replay,LemmaFeasibility.LEMMA_ID)) status="REPLAY_NOT_CONFIRMED";
                }
            }
        }
        var descriptor=new Descriptor(goal.sorts().stream().map(id->id==100?"lower":id==101?"upper":"foundation").toList(),
            plan.operations(),world.definitions().stream().filter(d->d.declaration().shape() instanceof Operation)
                .map(d->(Operation)d.declaration().shape()).map(op->op.body()==null?"fold-"+op.inputs().size():"composition-"+op.inputs().size()).distinct().toList(),
            risk(goal,new Context(teacher.concepts())),lemma.mechanism(),plan.mechanism(),plan.compound(),plan.depth(),
            plan.peer()==null?1:2,"typed-alpha-orientation-and-audited-dependency; semantic equivalence unresolved");
        return new Pair(world.family().id(),world.family().role(),key,descriptor.targetSyntax(),goal,lemma.statement(),lemma.key(),
            risk(lemma.statement(),new Context(teacher.concepts())),status,descriptor,List.copyOf(removal),List.copyOf(visible),obstacle,
            teaching,without,portfolio,acquisition,with,replay,System.nanoTime()-start);
    }

    static LemmaFeasibility.Trial portfolio(Corpus corpus, Statement goal, Path path, int budget, long deadline) throws Exception {
        if(LemmaFeasibility.spent(deadline)) return new LemmaFeasibility.Trial("WALL_CENSORED",budget,0,0,0,"multigoal-portfolio",null,null);
        var world=new MultiGoalProof(new Context(corpus.concepts()),goal,12);
        var search=InductionSearch.search(world,world.initial(),32,budget,0);
        if(search.proof()==null||LemmaFeasibility.spent(deadline)) {
            return new LemmaFeasibility.Trial(LemmaFeasibility.spent(deadline)?"WALL_CENSORED":"BOUNDED_UNRESOLVED",
                budget,search.work(),search.nanos(),0,"multigoal-portfolio",null,null);
        }
        return certify(corpus.forkVerifiedPrefix(),goal,search.proof(),LemmaFeasibility.TARGET_ID,path,"multigoal-portfolio",search.work(),search.nanos());
    }

    static LemmaFeasibility.Trial certify(Corpus branch, Statement st, Proof proof, int id, Path path, String method, int work, long search) throws Exception {
        long start=System.nanoTime();
        var outcome=branch.submit(new Concept.Proposal(id,new Claim(st,proof),List.of()),path,LemmaFeasibility.NATIVE_MILLIS);
        return new LemmaFeasibility.Trial(outcome.decision().status().name(),SHORT,work,search,System.nanoTime()-start,
            method,path.resolve("Candidate.lean").toString(),outcome);
    }

    static World sealedWorld(Path prepared, int id, LeanVerifier verifier) throws Exception {
        var seal=read(prepared.resolve("seal.json"),Seal.class);
        var file=prepared.resolve("world-"+id+"/world.json");
        if(!Curriculum.sha(file).equals(seal.worlds().get(id))||!seal.engine().equals(Experiment.engineHash())
            ||!seal.profile().equals(Curriculum.sha(prepared.resolve("profile.json")))
            ||!seal.nativeBinary().equals(verifier.binaryHash())
            ||!seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            ||!seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))) throw new IOException("Curriculum seal changed");
        var world=read(file,World.class);
        if(world.family().role().startsWith("test")) throw new IOException("Reserved outcome: collection refused");
        return world;
    }

    private static boolean trivialProof(Proof p) {
        return switch(p) {
            case Convert ignored -> true;
            case Symmetry s -> trivialProof(s.inner());
            case Chain c -> trivialProof(c.first())&&trivialProof(c.second());
            default -> false;
        };
    }

    static String risk(Statement st, Context context) {
        return CurriculumGraph.riskFingerprint(new CurriculumWorld.Task("",0,st.sorts(),st.premises(),st.goal(),1),context);
    }

    static long deadlineMillis(long millis) { return System.nanoTime()+millis*1_000_000L; }

    private static void define(Corpus corpus,List<TypedStudy.Admission> all,Path dir,int id,Concept.Shape value) throws Exception {
        new Context(corpus.concepts()).validate(value);
        var declaration=new Concept.Proposal(id,value,List.of());
        var receipt=corpus.submit(declaration,dir.resolve(declaration.name()),8000);
        if(receipt.decision().status()!=LeanVerifier.Status.VERIFIED) throw new IOException("Unverified construction "+id);
        all.add(new TypedStudy.Admission(declaration,receipt.decision()));
    }

    static <T> T read(Path file,Class<T> cls) throws IOException { return JsonFiles.JSON.readValue(file.toFile(),cls); }

    private Curriculum071() {}
}
