package genesis.observatory;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class WitnessReport {
    static void render(Path target,Path study) throws IOException {
        var root=study.toRealPath();
        var output=target.toAbsolutePath().normalize();
        Main.require(!Files.exists(root.resolve("universe.json")),"Expected a completed offline witness study");
        var payload=Main.JSON.createObjectNode();
        var rows=Main.JSON.readTree(root.resolve("oracle/oracle.json").toFile());
        var residuals=Main.JSON.readTree(root.resolve("residual/residuals.json").toFile());
        var summary=Main.JSON.readTree(root.resolve("summary.json").toFile());
        payload.set("summary",summary);
        payload.set("rows",rows);
        for(var item:rows) {
            var row=(ObjectNode)item;
            int family=row.path("family").asInt(),epoch=row.path("epoch").asInt();
            Main.require(family==80811||family==80827||family==80847,"Reserved family in historical witness input");
            row.put("label",TheoryReport.notation(row.path("statement"),0));
            row.remove("available");
            for(int i=0;i<row.path("sources").size();i++) {
                var source=(ObjectNode)row.path("sources").get(i);
                source.put("label",Notation.term(source.path("term")));
                InventionReport.certificate(source.path("matched"),root,output);
                InventionReport.certificate(source.path("extended"),root,output);
                for(var residual:residuals) {
                    if(residual.path("family").asInt()!=family||residual.path("epoch").asInt()!=epoch
                        ||residual.path("expression").asInt()!=i) continue;
                    var value=(ObjectNode)residual.deepCopy();
                    value.put("label",InventionReport.equation(value.path("residual").path("goal")));
                    ((ObjectNode)value.path("typed")).remove("events");
                    if(value.path("fallback").isObject()) ((ObjectNode)value.path("fallback")).remove("portfolio");
                    InventionReport.certificate(value,root,output);
                    source.set("residual",value);
                }
            }
        }
        String json=Main.JSON.writeValueAsString(payload).replace("<","\\u003c").replace("\u2028","\\u2028").replace("\u2029","\\u2029");
        Files.writeString(output,Main.resource("witness.html").replace("/*WITNESS_DATA*/",json),StandardOpenOption.CREATE_NEW);
    }

    private WitnessReport() {}
}
