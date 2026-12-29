package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class Repair019Test {
    @TempDir Path home;

    @Test void nestedInductionAcrossListsAndArithmeticIsAudited() throws Exception {
        var spec=interaction();
        var goal=Theory018.parse(spec,"∀ (xs : Seq) (n : U), blend xs n = synonym xs n");
        var proof=Repair019.proof(home,spec,goal,ObservationStudy.verifier(),List.of(),22000,false);
        assertEquals("VERIFIED",proof.status(),()->proof.source()==null?proof.branches().toString():proof.source());
        assertEquals(2,proof.depth());
        var receipt=proof.audit().decision();
        assertTrue(receipt.dependencies().containsAll(List.of("Genesis.U.rec","Genesis.Seq.rec")));
        assertTrue(receipt.axioms().isEmpty());
    }

    @Test void treeCertificateUsesTwoInductionHypotheses() throws Exception {
        var spec=Lineage019.spec("trees",1);
        var target=Theory018.parse(spec,"∀ (x : Tree), mirror (mirror x) = x");
        var proof=Repair019.proof(home,spec,target,ObservationStudy.verifier(),List.of(),22000,false);
        assertEquals("VERIFIED",proof.status());
        assertTrue(proof.branches().stream().anyMatch(b->b.goal().inductionHypotheses().size()==2));
        String source=Files.readString(Path.of(proof.source()));
        assertTrue(source.contains("ind0h0") && source.contains("ind0h1"));
    }

    @Test void theoremApplicationDischargesTwoScopedPremises() throws Exception {
        var spec=interaction();
        var v=ObservationStudy.verifier();
        var lemma=Theory018.parse(spec,"∀ (xs : Seq) (n : U), (n = n) → (xs = xs) → blend xs n = synonym xs n");
        var checked=Repair019.proof(home,spec,lemma,v,List.of(),22000,false);
        assertEquals("VERIFIED",checked.status());
        var target=Theory018.parse(spec,"∀ (xs : Seq) (n : U), U.s (blend xs n) = U.s (synonym xs n)");
        var composed=Repair019.proof(home,spec,target,v,List.of(checked.fact()),22000,false);
        assertEquals("VERIFIED",composed.status());
        assertEquals(List.of(checked.fact().id()),composed.dependencies());
    }

    private static Territory018.Spec interaction() {
        var spec=Territory018.spec("lists");
        var ops=new ArrayList<>(spec.ops());
        var basis=new ArrayList<>(spec.basis());
        var rules=new ArrayList<>(spec.rules());
        for(var name:List.of("blend","synonym")) {
            var base=name.equals("blend")?"plus n U.z":"n";
            ops.add(new Territory018.Op(name,Territory018.Sort.U,List.of(Territory018.Sort.Seq,Territory018.Sort.U),false));
            basis.add(new LeanVerifier.Declaration("Genesis."+name,"definition",
                "noncomputable def "+name+" (xs : Seq) : U → U := Seq.rec (fun n => "+base+
                    ") (fun _ _ r n => r (U.s n)) xs",null));
            var compute="compute"+rules.size();
            basis.add(new LeanVerifier.Declaration("Genesis."+compute,"theorem",
                "theorem "+compute+" (n : U) : "+name+" Seq.nil n = "+base+" := rfl",null));
            var n=Territory018.t("$n"); var h=Territory018.t("$h"); var xs=Territory018.t("$xs");
            rules.add(new Territory018.Rule(Territory018.t(name,Territory018.t("Seq.nil"),n),
                name.equals("blend")?Territory018.t("plus",n,Territory018.t("U.z")):n));
            compute="compute"+rules.size();
            basis.add(new LeanVerifier.Declaration("Genesis."+compute,"theorem",
                "theorem "+compute+" (h : U) (xs : Seq) (n : U) : "+name+" (Seq.cons h xs) n = "+
                    name+" xs (U.s n) := rfl",null));
            rules.add(new Territory018.Rule(Territory018.t(name,Territory018.t("Seq.cons",h,xs),n),
                Territory018.t(name,xs,Territory018.t("U.s",n))));
        }
        return new Territory018.Spec("lists",Territory018.Sort.Seq,List.copyOf(ops),List.copyOf(basis),List.copyOf(rules));
    }

    @Test void typedWireRepresentsFreshDefinitionsWithoutNewTokens() {
        var spec=Lineage019.spec("arithmetic",0);
        var goal=Theory018.parse(spec,"∀ (x : U), lineageOp x U.z = x");
        var failed=Induction019.prove(spec,goal,List.of(),new Induction019.Meter(1000));
        var state=ProofWire019.encode(spec,failed,List.of(),List.of());
        assertFalse(state.tree().isEmpty());
        var introduced=state.symbols().stream().filter(s->s.displayName().equals(Lineage019.OP)).findFirst().orElseThrow();
        assertEquals(2,introduced.equations().size());
        var other=Lineage019.track("arithmetic",1);
        assertNotEquals(Lineage019.track("arithmetic",0).definitionHash(),other.definitionHash());
        assertTrue(state.tree().stream().anyMatch(f->f.parent()>=0));
    }
}
