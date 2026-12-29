package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class TheoryReport {
    private static final String[] RECEIPTS={"trial","withoutProcedure","auxiliary","afterAuxiliary"};
    static void render(Path target,Path study) throws IOException {
        var root=study.toRealPath();
        var output=target.toAbsolutePath().normalize();
        Main.require(Files.isRegularFile(root.resolve("prepared/seal.json")) && !Files.exists(root.resolve("universe.json")),
            "Expected a completed offline theory study");
        var payload=Main.JSON.createObjectNode();
        payload.set("summary",Main.JSON.readTree(root.resolve("summary.json").toFile()));
        var trajectories=payload.putArray("trajectories");
        try (var dirs=Files.list(root.resolve("trajectories"))) {
            for (var dir:dirs.filter(Files::isDirectory).sorted().toList()) {
                var value=(ObjectNode)Main.JSON.readTree(dir.resolve("trajectory.json").toFile());
                Main.require(value.path("family").asInt()<80900,"Reserved trajectory in report input");
                var corpus=Main.JSON.readTree(dir.resolve("corpus.json").toFile());
                value.set("corpus",corpus);
                for (var epoch:value.path("epochs")) {
                    for (var item:epoch.path("turns")) {
                        var turn=(ObjectNode)item;
                        var statement=turn.path("statement");
                        turn.put("label",statement.path("logical").isObject()?notation(statement.path("logical"),0)
                            :InventionReport.equation(statement.path("equation").path("goal")));
                        for(String key:RECEIPTS) InventionReport.certificate(turn.path(key),root,output);
                        InventionReport.certificate(turn.path("withholding").path("outcome"),root,output);
                        if(turn.path("trial").path("result").isObject()) {
                            var result=(ObjectNode)turn.path("trial").path("result");
                            result.remove("certificate");
                            for (var witness: result.path("witnesses")) {
                                ((ObjectNode)witness).put("label",Notation.term(witness.path("term")));
                            }
                        }
                    }
                    var audit=epoch.path("conceptAudit");
                    if(audit.isObject()) {
                        int id=880000+20*epoch.path("epoch").asInt();
                        Path file=dir.resolve("epoch-"+epoch.path("epoch").asInt()).resolve("c"+id).resolve("Candidate.lean").toRealPath();
                        Main.require(file.startsWith(root)&&Main.sha(file).equals(audit.path("sourceSha256").asText()),"Invalid concept certificate");
                        ((ObjectNode)audit).put("certificateHref",output.getParent().relativize(file).toString());
                    }
                }
                for(var entry:corpus) {
                    var shape=(ObjectNode)entry.path("declaration").path("shape");
                    if(shape.path("form").asText().equals("constructiveDefinition")) {
                        shape.put("label",notation(shape.path("body"),shape.path("parameters").size()));
                    }
                    shape.remove("certificate");
                    shape.remove("proof");
                }
                trajectories.add(value);
            }
        }
        String json=Main.JSON.writeValueAsString(payload).replace("<","\\u003c").replace("\u2028","\\u2028").replace("\u2029","\\u2029");
        Files.writeString(output,Main.resource("theory.html").replace("/*THEORY_DATA*/",json),StandardOpenOption.CREATE_NEW);
    }

    static String notation(JsonNode p,int index) {
        return switch(p.path("logical").asText()) {
            case "equality" -> InventionReport.equation(p.path("equality"));
            case "relation" -> {
                var args=new java.util.ArrayList<String>();
                p.path("arguments").forEach(a->args.add(Notation.term(a)));
                yield "c"+p.path("id").asInt()+"("+String.join(", ",args)+")";
            }
            case "implication" -> "("+notation(p.path("premise"),index)+" ⇒ "+notation(p.path("conclusion"),index)+")";
            case "conjunction" -> "("+notation(p.path("left"),index)+" ∧ "+notation(p.path("right"),index)+")";
            case "universal", "existential" -> (p.path("logical").asText().equals("universal")?"∀ ":"∃ ")
                +"v"+index+" : "+(p.path("sort").asInt()==0?"U":"c"+p.path("sort").asInt())+" · "+notation(p.path("body"),index+1);
            default -> "";
        };
    }

    private TheoryReport() {}
}
