package genesis.learning;

import ai.djl.Device;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Main {
    public static void main(String[] args) throws Exception {
        System.setProperty("ai.djl.offline", "true");
        System.setProperty("ai.djl.pytorch.num_threads", System.getProperty("ai.djl.pytorch.num_threads", "1"));
        System.setProperty("ai.djl.pytorch.num_interop_threads", System.getProperty("ai.djl.pytorch.num_interop_threads", "1"));
        String requestedDevice = System.getProperty("genesis.device", "cpu");
        Data.require(requestedDevice.equals("cpu") || requestedDevice.equals("gpu"), "genesis.device must be cpu or gpu");
        Device device = requestedDevice.equals("gpu") ? Device.gpu() : Device.cpu();
        if (args.length == 0) throw new IllegalArgumentException("""
            Commands:
              train DATASET CHECKPOINT ARCHITECTURE EPOCHS SEED [PARENT]
              select DATASET SELECTION CHECKPOINT...
              choose CHECKPOINT REQUEST CHOICE
              choose-historical REFERENCE REQUEST CHOICE
              transfer ORIGINAL_WEIGHTS REFERENCE PORTABLE_WEIGHTS
              migration REFERENCE REPORT
              profile REFERENCE REPORT
              oracle HISTORICAL_PILOT WIDE_LAB REFERENCE REPORT
              probe-report HISTORICAL_PILOT PROBE_RUN REPORT
              assemble DATASET FRESH_PILOT...
              lock HISTORICAL_PILOT LOCK FRESH_PILOT...
              confirm PROTOCOL HISTORICAL_PILOT FRESH_PILOT OUTPUT_DIR LINEAR NEURAL [EXCLUDED_PILOT...]
              research CONFIG RUN_ROOT [MAX_PHASES]
              evaluate DATASET LOCK REFERENCE SELECTION REPORT CHECKPOINT...
              historical-review DATASET LOCK SELECTION REPORT CANDIDATE [CHECKPOINT...]
              conjecture-fit NEW_OUTPUT DATASET PROFILE [PARENT]
              conjecture-serve WEIGHTS
              controller-schema
              controller-initialize NEW_OUTPUT RESEARCH_PROFILE.json
              controller-observation-development NEW_OUTPUT DATASET OBSERVATION_PROFILE.json
              controller-observation-check FIT DATASET OBSERVATION_PROFILE.json
            """);
        switch (args[0]) {
            case "conjecture-fit" -> {
                Data.require(args.length == 4 || args.length == 5, "Expected output, dataset, profile and optional parent checkpoint");
                ConjectureDecoder.fit(path(args, 1), path(args, 2), path(args, 3), args.length == 5 ? path(args, 4) : null, device);
            }
            case "conjecture-serve" -> {
                Data.require(args.length == 2, "Expected a decoder checkpoint");
                ConjectureDecoder.serve(path(args, 1), device);
            }
            case "controller-behavior-development" -> {
                Data.require(args.length == 4, "Expected output, training-side dataset and behavior profile");
                BehaviorDevelopmentFit.run(path(args, 1), path(args, 2), path(args, 3), device);
            }
            case "controller-schema" -> {
                Data.require(args.length == 1, "Expected no arguments");
                try (var typed = new ResearchController(device, 6209301, false);
                     var linear = new ResearchController(device, 6209301, true)) {
                    System.out.println(Data.JSON.writeValueAsString(Map.of("schema", ResearchController.SCHEMA,
                        "typedParameters", typed.parameterCount(), "linearParameters", linear.parameterCount(),
                        "productionPromotion", false)));
                }
            }
            case "controller-initialize" -> {
                Data.require(args.length == 3, "Expected a new output directory and registered profile");
                System.out.println(Data.JSON.writeValueAsString(ResearchController.initialCheckpoint(path(args, 1), path(args, 2), device)));
            }
            case "controller-observation-development" -> {
                Data.require(args.length == 4, "Expected output, training-side dataset and observation profile");
                System.out.println(Data.JSON.writeValueAsString(ObservationDevelopmentFit.run(path(args, 1), path(args, 2), path(args, 3), device)));
            }
            case "controller-observation-check" -> {
                Data.require(args.length == 4, "Expected fitted checkpoint, training-side dataset and observation profile");
                System.out.println(Data.JSON.writeValueAsString(ObservationDevelopmentFit.predictions(path(args, 1), path(args, 2), path(args, 3), device)));
            }
            case "curriculum-fit" -> {
                if (args.length != 4) throw new IllegalArgumentException("Expected output, data and research authorization");
                CurriculumFit.run(path(args, 1), path(args, 2), path(args, 3), device);
            }
            case "curriculum-score" -> {
                if (args.length != 2) throw new IllegalArgumentException("Expected a frozen research model");
                CurriculumFit.score(path(args, 1), device);
            }
            case "train" -> Training.train(path(args, 1), path(args, 2),
                Policy.Architecture.valueOf(args[3].toUpperCase(Locale.ROOT)), Integer.parseInt(args[4]),
                Integer.parseInt(args[5]), device, args.length > 6 ? path(args, 6) : null);
            case "select" -> Training.select(path(args, 1), path(args, 2), paths(args, 3));
            case "choose", "choose-historical" -> {
                var request = Data.read(path(args, 2));
                try (var policy = args[0].equals("choose") ? Training.restore(path(args, 1), device)
                        : Migration.historical(path(args, 1), device)) {
                    var prediction = policy.predict(new Encoding().encode(request));
                    var action = request.required("actions").get(prediction.selected());
                    Data.require(action.required("valid").asBoolean(), "Masked action selected");
                    Data.write(path(args, 3), Map.of("version", 1, "request", request.required("id").asText(),
                        "action", action.required("id").asText()));
                }
            }
            case "migration" -> Migration.verify(path(args, 1), path(args, 2), device);
            case "transfer" -> Migration.transfer(path(args, 1), path(args, 2), path(args, 3));
            case "profile" -> Evaluation.profile(path(args, 1), path(args, 2), device);
            case "probe-report" -> ProbeAnalysis.report(path(args, 1), path(args, 2), path(args, 3));
            case "oracle" -> {
                var historical = path(args, 1);
                var eligible = Campaign.narrow(historical, path(args, 2));
                Evaluation.evaluate(eligible, Map.of(), historical.resolve("dataset"), path(args, 3),
                    null, path(args, 4), List.of(), device, Map.of("source", args[2], "scope", "historical within-family, primary only"));
            }
            case "lock" -> Campaign.lock(path(args, 1), path(args, 2), paths(args, 3));
            case "assemble" -> Campaign.assemble(path(args, 1), paths(args, 2));
            case "confirm" -> Research.confirm(path(args, 1), path(args, 2), path(args, 3), path(args, 4), path(args, 5),
                path(args, 6), paths(args, 7), device);
            case "research" -> Research.run(path(args, 1), path(args, 2), args.length > 3 ? Integer.parseInt(args[3]) : Integer.MAX_VALUE, device);
            case "historical-review" -> HistoricalReview.review(path(args, 1), path(args, 2), path(args, 3),
                path(args, 4), args[5], paths(args, 6), device);
            case "evaluate" -> {
                String hash = Data.sha(path(args, 1).resolve("dataset.json"));
                Data.require(hash.equals(Data.read(path(args, 2)).required("trainingDataset").asText()), "Evaluation lock is for another dataset");
                var locked = Campaign.readLock(path(args, 2));
                Data.require(!locked.rows().isEmpty(), "No independently held-out states");
                Evaluation.evaluate(locked.rows(), locked.cohorts(), path(args, 1), path(args, 3),
                    path(args, 4), path(args, 5), paths(args, 6), device, Map.of(
                        "dataset", hash, "lock", Data.sha(path(args, 2)), "selection", Data.sha(path(args, 4))));
            }
            default -> throw new IllegalArgumentException("Unknown command: " + args[0]);
        }
    }

    private static Path path(String[] args, int i) { return Path.of(args[i]); }
    private static List<Path> paths(String[] args, int i) {
        return Arrays.stream(args, i, args.length).map(Path::of).toList();
    }

    private Main() {}
}
