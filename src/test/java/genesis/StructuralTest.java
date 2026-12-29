package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class StructuralTest {
    @TempDir Path temp;

    @Test
    void generatedInductiveFoldInductionAndCitedReuseAreKernelChecked() throws Exception {
        var corpus = new Corpus(verifier("StructuralAuditV2"));
        var empty = new Context(corpus.concepts());
        var planner = new TypedExplore(empty, 5, 0, 1, 0);
        admit(corpus, 1, planner.types().getFirst());
        var structure = new Context(corpus.concepts());
        var op = new TypedExplore(structure, 5, 0, 1, 0).operations().getFirst();
        assertInstanceOf(Operation.class, op);
        admit(corpus, 2, op);
        var context = new Context(corpus.concepts());
        var goals = new TypedExplore(context, 5, 0, 1, 0).goals();
        var universal = goals.getFirst();
        var induction = new TypedProofSearch(context, 384, () -> false, true).prove(universal);
        assertInstanceOf(Eliminate.class, induction.proof());
        var result = admit(corpus, 3, new Claim(universal, induction.proof()));
        assertTrue(result.decision().dependencies().contains("Genesis.c1.rec"));

        var later = goals.get(1);
        assertNotEquals(Typed.canonical(new Claim(later, null), String::valueOf),
            Typed.canonical(new Claim(universal, null), String::valueOf));
        var rewrite = new TypedProofSearch(new Context(corpus.concepts()), 384, () -> false, true).prove(later);
        assertTrue(Typed.proofReferences(rewrite.proof()).contains("Genesis.c3"));
        assertTrue(admit(corpus, 4, new Claim(later, rewrite.proof())).decision().dependencies().contains("Genesis.c3"));
    }

    @Test
    void recursorsRequireAnAdmittedSingleInductiveAndCleanClosure() throws Exception {
        var old = verifier("ConceptAudit");
        var approved = verifier("StructuralAuditV2");
        var generated = "inductive c1 where | j0 : c1 | j1 : c1 → c1\n";
        var rec = "noncomputable def c2 (x : c1) : c1 := c1.rec (motive := fun _ => c1) c1.j0 (fun _ r => r) x\n";
        assertRejects(old, "old", List.of(generated), List.of("Genesis.c1"), rec, "Genesis.c1.rec");
        assertRejects(approved, "withheld", List.of(generated), List.of(), rec, "Genesis.c1.rec");
        assertRejects(approved, "foreign", List.of(), List.of(),
            "noncomputable def c2 (x : Nat) : Nat := Nat.rec (motive := fun _ => Nat) Nat.zero (fun _ r => r) x\n", "Nat.rec");
        assertRejects(approved, "axiom", List.of("axiom c1 : U\n"), List.of("Genesis.c1"),
            "noncomputable def c2 : U := c1\n", "Genesis.c1");
        assertRejects(approved, "placeholder", List.of("def c1 : U := sorry\n"), List.of("Genesis.c1"),
            "noncomputable def c2 : U := c1\n", "sorryAx");
        assertRejects(approved, "unsafe", List.of(), List.of(),
            "unsafe def c2 : U := U.z\n", "Genesis.c2");
        var partial = approved.verify(temp.resolve("partial"), List.of(), List.of(), "Genesis.c2", "definition",
            "partial def c2 (x : Unit) : Unit := c2 x\n", 5000);
        assertNotEquals(LeanVerifier.Status.VERIFIED, partial.decision().status(), partial.toString());
    }

    @Test
    void ordinaryEqualitySearchInstantiatesASeparateAuditedConceptAndSuppressesAlphaDuplicates() throws Exception {
        var corpus = new Corpus(verifier("ConceptAudit"));
        var x = new Syntax.Var(Syntax.Variable.X);
        var y = new Syntax.Var(Syntax.Variable.Y);
        var f = new Syntax.Definition(1, new Syntax.Var(Syntax.Variable.A), new Syntax.Succ(new Syntax.Var(Syntax.Variable.R)));
        assertEquals(LeanVerifier.Status.VERIFIED, corpus.submit(f, temp.resolve("operation"), 5000).decision().status());
        var goal = new Syntax.Equation(new Syntax.Call(1, new Syntax.Zero(), x), x);
        var profile = SearchProfile.reference(Config.defaults(0));
        var familyProof = new ProofSearch(profile, new ProofSearch.Knowledge(List.of(f), List.of()), () -> false).prove(goal);
        assertNotNull(familyProof.proof());
        admit(corpus, 1, new Concept.Generalized(goal, familyProof.proof()));

        var earlier = CorpusRetrieval.equalities(corpus.concepts());
        assertEquals(1, CorpusRetrieval.duplicate(new Syntax.Equation(y,
            new Syntax.Call(1, new Syntax.Zero(), y)), earlier).id());
        var theorem = new Syntax.Equation(new Syntax.Call(1, new Syntax.Zero(), new Syntax.Succ(y)), new Syntax.Succ(y));
        assertNull(CorpusRetrieval.duplicate(theorem, earlier));
        var proof = new ProofSearch(profile, new ProofSearch.Knowledge(List.of(f), List.of(), earlier), () -> false).prove(theorem);
        assertEquals("certified-corpus-instance", proof.method());
        var verified = corpus.submit(new Syntax.Theorem(1, theorem, proof.proof()), temp.resolve("instance"), 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, verified.decision().status());
        assertTrue(verified.decision().dependencies().contains("Genesis.c1"));
    }

    @Test
    void primitiveEnvironmentUnfoldsNestedRightHandTermsAndChecksTheCertificate() throws Exception {
        var corpus = new Corpus(verifier("StructuralAuditV2"));
        var x = new Variable(0);
        admit(corpus, 1, new Operation(List.of(U), U, List.of(), List.of(), x));
        var left = new Constructor(U, 1, List.of(x));
        var right = new Constructor(U, 1, List.of(Parametric.call(1, x)));
        var statement = new Statement(List.of(U), new Equality(left, right), List.of(), 0);
        var context = new Context(corpus.concepts());
        var environment = new ProofEnvironment(context, statement, 3);
        var work = new ProofEnvironment.Work(32);
        var moves = environment.offer(environment.initial(), work);
        assertEquals(1, moves.size());
        var move = moves.getFirst();
        assertEquals(ProofEnvironment.Side.RIGHT, move.side());
        assertEquals(ProofEnvironment.Kind.UNFOLD, move.kind());
        assertEquals(List.of(0), move.step().path());
        var limited = environment.breadthFirst(1);
        assertTrue(limited.cutoff());
        assertNull(limited.proof());
        var result = environment.breadthFirst(32);
        assertNotNull(result.proof());
        admit(corpus, 2, new Claim(statement, result.proof()));
    }

    @Test
    void typedRelationsCheckTheirArgumentCarriersAndFiniteRefutationIsSeparate() {
        var p = new Concept.Proposal(1, new Data(List.of(List.of(), List.of(), List.of(SELF))), List.of());
        var q = new Concept.Proposal(2, new Data(List.of(List.of(), List.of(1))), List.of());
        var context = new Context(List.of(p, q));
        var x = new Variable(0);
        var bad = new Relation(List.of(1, 2), new Equality(x, new Variable(1)));
        assertThrows(IllegalArgumentException.class, () -> context.validate(bad));
        var falseGoal = new Statement(List.of(1), new Equality(x, new Constructor(1, 0, List.of())), List.of(), 0);
        assertNotNull(TypedProofSearch.finite(falseGoal, context, () -> false).counterexample());
        assertNull(new TypedProofSearch(context, 384, () -> false, true).prove(falseGoal).proof());
    }

    private LeanVerifier verifier(String audit) throws Exception {
        return new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean", audit + ".lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
    }

    private LeanVerifier.Outcome admit(Corpus corpus, int id, Concept.Shape shape) throws Exception {
        var named = new Concept.Proposal(id, shape, List.of());
        new Context(corpus.concepts()).validate(shape);
        var result = corpus.submit(named, temp.resolve("c" + id), 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, result.decision().status(), result.toString());
        return result;
    }

    private void assertRejects(LeanVerifier verifier, String label, List<String> prefix, List<String> names,
                              String source, String forbidden) throws Exception {
        var outcome = verifier.verify(temp.resolve(label), prefix, names, "Genesis.c2", "definition", source, 5000);
        assertEquals(LeanVerifier.Status.REJECTED, outcome.decision().status(), outcome.toString());
        var flags = new ArrayList<>(outcome.decision().axioms());
        flags.addAll(outcome.decision().forbidden());
        assertTrue(flags.contains(forbidden), outcome.toString());
    }
}
