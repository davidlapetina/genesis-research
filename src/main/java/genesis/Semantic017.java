package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Systematic definitional-redundancy sample of authenticated new corpus lineages. */
public final class Semantic017 {
    public static void main(String[] args) throws Exception {
        Study017.registration();
        var run = Path.of(args[0]).toRealPath();
        var statistics = new TreeMap<String,int[]>();
        for (String part : List.of("scaling","scaling-million")) {
            var root = Study017.PRIOR.resolve(part);
            try (var stream = Files.list(root.resolve("commits"))) {
                var files = stream.sorted().toList();
                for (int site = 0; site < files.size(); site += 11) {
                    var item = JsonFiles.JSON.readValue(files.get(site).toFile(),Fresh015.Stored.class);
                    var commit = item.verification();
                    var bases = Panel016.rows(Storage015.object(root,commit.digest()),commit.digest());
                    String basisHash = item.files().get(commit.basis()).digest();
                    var basisFile = Storage015.object(root,basisHash);
                    Storage015.verify(basisFile,commit.basisDigest());
                    Factory013.Basis basis;
                    try (var input = new java.util.zip.GZIPInputStream(Files.newInputStream(basisFile))) {
                        basis = JsonFiles.JSON.readValue(input,Factory013.Basis.class);
                    }
                    var context = new Context(basis.declarations());
                    var old = new HashSet<String>();
                    var normalized = new HashSet<String>();
                    int changed = 0, sampled = 0;
                    for (int i = 0; i < bases.size(); i+=7) {
                        var statement = JsonFiles.JSON.treeToValue(bases.get(i).required("statement"),Proposition.class);
                        var raw = Factory012.canonical(statement);
                        var simple = Factory012.canonical(normalize(context,statement));
                        old.add(raw);
                        normalized.add(simple);
                        if (!raw.equals(simple)) changed++;
                        sampled++;
                    }
                    var s = statistics.computeIfAbsent(part + "/" + basis.environment(),k -> new int[5]);
                    s[0]++; s[1] += sampled; s[2] += old.size(); s[3] += normalized.size(); s[4] += changed;
                }
            }
        }
        var rows = new ArrayList<Map<String,Object>>();
        for (var item : statistics.entrySet()) {
            var s=item.getValue();
            rows.add(Map.of("family",item.getKey(),"shards",s[0],"sample",s[1],"before",s[2],"after",s[3],"changed",s[4]));
        }
        Storage015.commit(run.resolve("semantic-audit.json"),Map.of("strideShards",11,"strideRows",7,"normalizationFuel",10,
            "rows",rows,"interpretation","Within-shard canonical forms after bounded definitional normalization"));
    }

    private static Proposition normalize(Context c,Proposition p) {
        return switch(p) {
            case Atom a -> new Atom(new Equality(ProofProgram09.normalize(c,a.equality().left(),10),ProofProgram09.normalize(c,a.equality().right(),10)));
            case Constructive.Relation r -> new Constructive.Relation(r.id(),r.arguments().stream().map(t -> ProofProgram09.normalize(c,t,10)).toList());
            case All a -> new All(a.sort(),normalize(c,a.body()));
            case Some s -> new Some(s.sort(),normalize(c,s.body()));
            case Both b -> new Both(normalize(c,b.left()),normalize(c,b.right()));
            case Implies i -> new Implies(normalize(c,i.premise()),normalize(c,i.conclusion()));
        };
    }

    private Semantic017() {}
}
