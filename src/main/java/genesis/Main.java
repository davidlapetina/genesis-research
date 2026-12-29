package genesis;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) throw usage();
        Path directory = Path.of(args[1]);
        switch (args[0]) {
            case "conjecture-prepare" -> {
                if (args.length != 5) throw usage();
                GenerativeStudy.prepare(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
            }
            case "conjecture-adapt-data" -> {
                if (args.length != 6) throw usage();
                GenerativeStudy.adapt(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]), Path.of(args[5]));
            }
            case "conjecture-episode" -> {
                if (args.length != 8) throw usage();
                GenerativeStudy.run(directory, Path.of(args[2]), Integer.parseInt(args[3]), args[4], Path.of(args[5]),
                    args[6].equals("-") ? null : Path.of(args[6]), args[7].equals("-") ? null : Path.of(args[7]));
            }
            case "conjecture-withhold" -> {
                if (args.length != 6) throw usage();
                GenerativeStudy.withhold(directory, Path.of(args[2]), Integer.parseInt(args[3]), Path.of(args[4]), Path.of(args[5]));
            }
            case "behavior-prepare" -> {
                if (args.length != 5) throw usage();
                BehaviorStudy.prepare(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
            }
            case "behavior-investigate" -> {
                if (args.length != 4) throw usage();
                BehaviorStudy.investigate(directory, Path.of(args[2]), Integer.parseInt(args[3]));
            }
            case "observe-prepare" -> {
                if (args.length != 4) throw usage();
                print(ObservationStudy.prepare(directory, Path.of(args[2]), Path.of(args[3])));
            }
            case "observe-investigate" -> {
                if (args.length != 4) throw usage();
                print(java.util.Map.of("offers", ObservationStudy.investigate(directory, Path.of(args[2]), Integer.parseInt(args[3]))));
            }
            case "research-frontier" -> {
                if (args.length != 5) throw usage();
                print(java.util.Map.of("offers", ResearchFrontier.run(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]))));
            }
            case "research-exposure" -> {
                if (args.length < 3) throw usage();
                print(java.util.Map.of("targetKeys", ResearchFrontier.historicalKeys(directory,
                    java.util.Arrays.stream(args).skip(2).map(Path::of).toList())));
            }
            case "research-seal" -> {
                if (args.length != 4) throw usage();
                print(java.util.Map.of("targets", ResearchSeal.run(directory, Path.of(args[2]), Integer.parseInt(args[3]))));
            }
            case "induction-trace" -> {
                if (args.length != 3) throw usage();
                print(java.util.Map.of("fixtures", InductionTrace.run(directory, Path.of(args[2]))));
            }
            case "induction-replay" -> {
                if (args.length != 5) throw usage();
                print(java.util.Map.of("verified", InductionStudy.historical(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]))));
            }
            case "induction-opportunities" -> {
                if (args.length != 6) throw usage();
                print(java.util.Map.of("goals", InductionStudy.fresh(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]), Path.of(args[5]))));
            }
            case "induction-curriculum" -> {
                if (args.length != 4) throw usage();
                print(java.util.Map.of("sealed", InductionCurriculum.run(directory, Path.of(args[2]), Path.of(args[3]))));
            }
            case "transfer-diagnostic" -> {
                if (args.length != 5) throw usage();
                var result = TransferDiagnostic.run(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
                print(java.util.Map.of("family", result.get("family"), "results", directory.resolve("results.json").toString()));
            }
            case "curriculum-seal" -> {
                if (args.length != 4) throw usage();
                print(Curriculum.seal(directory, Path.of(args[2]), Path.of(args[3])));
            }
            case "curriculum-develop" -> {
                if (args.length != 3) throw usage();
                print(Curriculum.develop(directory, Path.of(args[2])));
            }
            case "curriculum-qualify" -> {
                if (args.length != 4) throw usage();
                print(CurriculumCampaign.qualify(directory, Path.of(args[2]), Path.of(args[3])));
            }
            case "curriculum-test" -> {
                if (args.length != 6) throw usage();
                print(CurriculumCampaign.test(directory, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]), Path.of(args[5])));
            }

            case "readiness-reserve" -> {
                if (args.length != 3) throw usage();
                var reservations = ReadinessPilot.reservations(Path.of(args[2]));
                if (Files.exists(directory)) throw new IOException("Reservations already exist");
                Files.createDirectory(directory);
                JsonFiles.write(directory.resolve("reservations.json"), reservations);
                print(reservations);
            }
            case "readiness-study" -> {
                if (args.length != 7) throw usage();
                var plan = Path.of(args[2]);
                ReadinessTracks.verifyReservation(Path.of(args[6]), plan);
                var result = ReadinessPilot.run(directory, plan, Integer.parseInt(args[3]), args[4], args[5]);
                print(java.util.Map.of("arm", result.arm(), "family", result.family(), "states", result.states().size(),
                    "declarations", result.corpus().size(), "elapsedNanos", result.elapsedNanos()));
            }
            case "readiness-screen" -> {
                if (args.length != 3) throw usage();
                print(ReadinessTracks.screen(directory, Path.of(args[2])));
            }

            case "structural-study" -> {
                if (args.length != 5) throw usage();
                var result = TypedStudy.run(directory, Path.of(args[2]), Integer.parseInt(args[3]), args[4]);
                print(java.util.Map.of("arm", result.arm(), "family", result.family(), "states", result.states().size(),
                    "declarations", result.corpus().size(), "elapsedNanos", result.elapsedNanos()));
            }
            case "structural-study-validate" -> {
                if (args.length != 4) throw usage();
                print(TypedStudyEvidence.validate(directory, Path.of(args[2]), Path.of(args[3])));
            }
            case "run" -> {
                if (args.length > 4) throw usage();
                print(Experiment.execute(directory, config(args), false, limit(args, 3)));
            }
            case "resume" -> {
                if (args.length > 3) throw usage();
                print(Experiment.execute(directory, null, true, limit(args, 2)));
            }
            case "inspect" -> {
                if (args.length != 2) throw usage();
                readRun(directory, () -> {
                    for (String file : new String[] {"manifest.json", "summary.json", "corpus.json"}) {
                        System.out.println(file);
                        System.out.println(Files.readString(directory.resolve(file)));
                    }
                });
            }
            case "export" -> {
                if (args.length != 3) throw usage();
                readRun(directory, () -> {
                    Path output = Files.createDirectory(Path.of(args[2]));
                    for (String file : new String[] {"Corpus.lean", "corpus.json", "manifest.json"}) {
                        Files.copy(directory.resolve(file), output.resolve(file));
                    }
                });
            }
            case "universe-create" -> {
                if (args.length > 3) throw usage();
                print(Universe.execute(directory, args[0], SearchProfile.reference(config(args)), 0, null));
            }
            case "experiment-create" -> {
                if (args.length != 3) throw usage();
                var profile = JsonFiles.JSON.readValue(Path.of(args[2]).toFile(), SearchProfile.class);
                print(Universe.execute(directory, args[0], profile, 0, null));
            }
            case "concept-create" -> {
                if (args.length != 4) throw usage();
                var profile = JsonFiles.JSON.readValue(Path.of(args[2]).toFile(), SearchProfile.class);
                var concepts = JsonFiles.JSON.readValue(Path.of(args[3]).toFile(), Concept.Options.class);
                print(Universe.execute(directory, args[0], profile, concepts, 0, null));
            }
            case "correct-create" -> {
                if (args.length != 5) throw usage();
                var profile = JsonFiles.JSON.readValue(Path.of(args[2]).toFile(), SearchProfile.class);
                var concepts = JsonFiles.JSON.readValue(Path.of(args[3]).toFile(), Concept.Options.class);
                var correction = JsonFiles.JSON.readValue(Path.of(args[4]).toFile(), Correction.class);
                print(Universe.execute(directory, args[0], profile, concepts, correction, 0, null));
            }
            case "family-create" -> {
                if (args.length != 4) throw usage();
                print(Universe.family(directory, Long.parseLong(args[2]), Integer.parseInt(args[3])));
            }
            case "policy-collect", "policy-request", "policy-structural" -> {
                boolean collect = !args[0].equals("policy-request");
                if (args.length != (collect ? 6 : 5)) throw usage();
                print(Universe.policy(directory, args[0], Path.of(args[2]), Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]), collect ? Integer.parseInt(args[5]) : 1, null, null));
            }
            case "policy-apply" -> {
                if (args.length != 5) throw usage();
                print(Universe.policy(directory, args[0], Path.of(args[2]), 0, 0, 1, Path.of(args[3]), Path.of(args[4])));
            }
            case "policy-recheck" -> {
                if (args.length != 5) throw usage();
                var input = Path.of(args[3]);
                Universe.policy(directory, args[0], Path.of(args[2]), 0, 0, 1, input.resolveSibling("frontier.json"), null);
                PolicyLab.recheck(input, Path.of(args[2]), Path.of(args[4]));
            }
            case "universe-audit-export" -> {
                if (args.length != 3) throw usage();
                print(Universe.auditExport(directory, Path.of(args[2])));
            }
            case "policy-probe" -> {
                if (args.length != 6) throw usage();
                var probe = new PolicyLab.Probe(Integer.parseInt(args[4]), SearchProfile.Strategy.valueOf(args[5]));
                print(Universe.policy(directory, args[0], Path.of(args[2]), 0, 0, 1, Path.of(args[3]), null, probe));
            }
            case "policy-commit" -> {
                if (args.length != 5) throw usage();
                print(Universe.commitChoice(directory, Path.of(args[2]), Path.of(args[3]), args[4]));
            }
            case "universe-run", "universe-resume" -> {
                if (args.length > 3) throw usage();
                print(Universe.execute(directory, args[0], null, limit(args, 2), null));
            }
            case "universe-inspect", "universe-checkpoint" -> {
                if (args.length != 2) throw usage();
                print(Universe.execute(directory, args[0], null, 0, null));
            }
            case "universe-export", "universe-lineage", "universe-benchmark" -> {
                if (args.length != 3) throw usage();
                print(Universe.execute(directory, args[0], null, 0, Path.of(args[2])));
            }
            case "dataset-validate" -> {
                if (args.length != 2) throw usage();
                print(ResearchData.validate(directory));
            }
            case "learning-build" -> {
                if (args.length < 3) throw usage();
                print(LearningData.build(directory, java.util.Arrays.stream(args).skip(2).map(Path::of).toList()));
            }
            case "learning-validate" -> {
                if (args.length != 2) throw usage();
                print(LearningData.validate(directory));
            }
            case "concept-compare" -> {
                if (args.length != 3) throw usage();
                print(LearningData.compare(directory, Path.of(args[2])));
            }
            case "experiment-compare" -> {
                if (args.length != 3) throw usage();
                print(ResearchData.compare(directory, Path.of(args[2])));
            }
            default -> throw usage();
        }
    }

    private static Config config(String[] args) throws IOException {
        if (args.length < 3) return Config.defaults(0);
        return args[2].endsWith(".json") ? JsonFiles.JSON.readValue(Path.of(args[2]).toFile(), Config.class)
            : Config.defaults(Long.parseLong(args[2]));
    }

    @FunctionalInterface
    private interface RunReader {
        void read() throws IOException;
    }

    private static void readRun(Path directory, RunReader reader) throws IOException {
        try (var channel = FileChannel.open(directory.resolve(".lock"), StandardOpenOption.READ);
             var lock = channel.tryLock(0, Long.MAX_VALUE, true)) {
            if (lock == null) throw new IOException("Run is already open for writing");
            reader.read();
        }
    }

    private static int limit(String[] args, int index) {
        int value = args.length <= index ? Integer.MAX_VALUE : Integer.parseInt(args[index]);
        if (value <= 0) throw usage();
        return value;
    }

    private static void print(Object result) throws java.io.IOException {
        System.out.println(JsonFiles.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(result));
    }

    private static IllegalArgumentException usage() {
        return new IllegalArgumentException("""
            Usage:
              induction-trace NEW_OUTPUT V060_RUN
              research-frontier NEW_OUTPUT STUDY.json REGISTERED_RUN COLLECTOR.jar
              conjecture-prepare NEW_OUTPUT PROFILE LEARNER HISTORICAL_RUN
              conjecture-adapt-data NEW_OUTPUT SEALED_RUN EPISODES LEARNER FROZEN_WEIGHTS
              conjecture-episode NEW_OUTPUT SEALED_RUN FAMILY POLICY LEARNER WEIGHTS_OR_DASH ADAPT_DATA_OR_DASH
              conjecture-withhold NEW_OUTPUT SEALED_RUN FAMILY LEARNER TRAJECTORIES
              behavior-prepare NEW_OUTPUT PROFILE.json REFERENCE.json EXPOSURE.json
              behavior-investigate NEW_OUTPUT SEALED_RUN FAMILY
              observe-prepare NEW_OUTPUT PROFILE.json EXPOSURE.json
              observe-investigate NEW_OUTPUT SEALED_RUN FAMILY
              research-exposure NEW_OUTPUT.json STUDY.json...
              research-seal NEW_OUTPUT REGISTERED_RUN RESERVED_FAMILY
              induction-replay NEW_OUTPUT TRACES.json V060_RUN GATE.json
              induction-opportunities NEW_OUTPUT STUDY.json RUN_ROOT SEARCH.json COLLECTOR.jar
              induction-curriculum NEW_OUTPUT CURRICULUM.json GATE.json
              transfer-diagnostic NEW_OUTPUT STUDY.json PROTOCOL.json COLLECTOR.jar
              run DIR [SEED|CONFIG.json] [NEW_EVENT_LIMIT]
              resume DIR [NEW_EVENT_LIMIT]
              inspect DIR
              export DIR NEW_OUTPUT_DIR
              universe-create DIR [SEED|CONFIG.json]
              experiment-create DIR PROFILE.json
              concept-create DIR PROFILE.json CONCEPT_OPTIONS.json
              correct-create DIR PROFILE.json CONCEPT_OPTIONS.json CORRECTION.json
              family-create DIR SEED STRUCTURAL_VARIANT
              policy-collect DIR OUTPUT_DIR SEED WIDTH STATES
              policy-structural DIR OUTPUT_DIR SEED WIDTH STATES
              policy-request DIR OUTPUT_DIR SEED WIDTH
              policy-apply DIR OUTPUT_DIR REQUEST.json CHOICE.json
              policy-probe DIR OUTPUT_DIR REQUEST.json PROOF_WORK STRATEGY
              policy-commit DIR REQUEST.json CHOICE.json MODEL_SHA256
              universe-run DIR [NEW_EVENT_LIMIT]
              universe-resume DIR [NEW_EVENT_LIMIT]
              universe-inspect DIR
              universe-checkpoint DIR
              universe-export DIR NEW_OUTPUT_DIR
              universe-lineage DIR SYMBOL
              universe-benchmark DIR NEW_OUTPUT_DIR
              dataset-validate EXPORT_DIR
              experiment-compare EXPORT_A EXPORT_B
              concept-compare EXPORT_A EXPORT_B
              learning-build NEW_OUTPUT_DIR EXPORT...
              learning-validate DATASET_DIR""");
    }

    private Main() {}
}
