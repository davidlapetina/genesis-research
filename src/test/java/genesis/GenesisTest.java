package genesis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;
import static org.junit.jupiter.api.Assertions.*;

class GenesisTest {
    @Test
    void kernelRejectsFalseInstanceEvenWhenFamilyIsTrue() throws Exception {
        var config = Config.defaults(0);
        var verifier = verifier(config);
        var corpus = new Corpus(verifier);
        var x = new Var(X);
        var truth = new Equation(x, x);
        var falseInstance = new Concept.Instance(2, new Equation(new Zero(), new Succ(new Zero())), List.of(new Zero()), false);
        var family = new Concept.Proposal(1, new Concept.ProvenFamily(truth, new Refl(x),
            List.of(new Concept.Instance(1, new Equation(new Zero(), new Zero()), List.of(new Zero()), false),
                falseInstance), null, "fixture"), List.of(1, 2));
        var outcome = corpus.submit(family, temp.resolve("false-instance"), 5000);
        assertEquals(LeanVerifier.Status.REJECTED, outcome.decision().status());
        assertTrue(corpus.concepts().isEmpty());
    }
    @Test
    void abstractionPreservesCorrelatedSubstitutions() {
        var a = new Equation(new Succ(new Var(X)), new Call(1, new Var(X), new Zero()));
        var b = new Equation(new Succ(new Succ(new Var(Y))), new Call(1, new Succ(new Var(Y)), new Zero()));
        var template = ConceptSearch.generalize(a, b);
        assertNotNull(template);
        assertTrue(Interest.instance(template, a));
        assertTrue(Interest.instance(template, b));
        assertEquals(1, template.binders().size());
    }

    @Test
    void generatedConceptsRequireTheirActualLeanDependencies() throws Exception {
        var config = Config.defaults(0);
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/ConceptAudit.lean")),
            foundation(), config);
        var corpus = new Corpus(verifier);
        var data = new Concept.Proposal(1, new Concept.Data(List.of(0, 1), true), List.of());
        var accepted = corpus.submit(data, temp.resolve("generated-type"), 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, accepted.decision().status());
        assertTrue(accepted.decision().dependencies().contains("Genesis.c1.j1"));
        var illegal = verifier.verify(temp.resolve("foreign-type"), List.of(), List.of(),
            "Genesis.c2", "inductive", "inductive c2 where | k : Nat → c2\n", 5000);
        assertEquals(LeanVerifier.Status.REJECTED, illegal.decision().status());
        assertTrue(illegal.decision().forbidden().contains("Nat"));
    }
    @TempDir Path temp;

    @Test
    void grammarAndBounds() {
        var config = Config.defaults(0);
        var definition = new Definition(1, new Var(A), new Succ(new Var(R)));
        var terms = Grammar.terms(List.of(new Zero(), new Var(X)), List.of(definition), 4, 10);
        assertEquals(10, terms.size());
        assertTrue(terms.stream().anyMatch(Call.class::isInstance));
        assertTrue(terms.stream().allMatch(t -> t.size() <= 4));
        var evaluator = new BoundedEvaluation(config, List.of(definition));
        Term call = new Call(1, new Var(X), new Var(Y));
        assertEquals(5, evaluator.evaluate(call, Map.of(X, 2, Y, 3)));
        assertThrows(BoundedEvaluation.Bound.class, () -> evaluator.evaluate(call, Map.of(X, 0, Y, 36)));
        var counterexample = ConjectureSearch.check(new Equation(new Var(X), new Var(Y)), evaluator, () -> false);
        assertNotNull(counterexample.counterexample());
        assertNotEquals(counterexample.counterexample().left(), counterexample.counterexample().right());
    }

    @Test
    void equalityIdentityIgnoresOrientationAndBoundVariableSpelling() {
        Equation a = new Equation(new Succ(new Var(X)), new Call(2, new Var(Y), new Var(X)));
        Equation b = new Equation(new Call(2, new Var(X), new Var(Z)), new Succ(new Var(Z)));
        assertEquals(a.canonical(), b.canonical());
        assertNotEquals(a.canonical(), new Equation(new Var(X), new Var(X)).canonical());
        Equation relocated = new Equation(new Succ(new Var(X)), new Call(31, new Var(Y), new Var(X)));
        assertEquals(a.canonical(id -> "shared-definition"), relocated.canonical(id -> "shared-definition"));
    }

    @Test
    void experienceCountsOnlyVerifiedUseForDelayedCredit() {
        Proof proof = new Trans(new Lemma(4, List.of()), new Symm(new Lemma(4, List.of())));
        assertEquals(List.of(4), Experience.lemmaReferences(proof));
        assertEquals(4, Experience.proofNodes(proof));
        var lemma = new Experience.Dependency("lemma-id", "Genesis.t4", 17, "session-1");
        var verified = new Experience.Observations(true, true, true, 5, 2, 4, List.of(lemma), List.of(lemma));
        var unresolved = new Experience.Observations(true, true, false, 5, 2, 4, List.of(), List.of());
        assertEquals(2, Experience.reward(verified));
        assertEquals(0, Experience.reward(unresolved));
    }

    @Test
    void interestKeepsRawObservationsIndependentOfWeights() {
        var goal = new Equation(new Call(1, new Var(X), new Call(2, new Var(Y), new Var(X))), new Var(X));
        var observations = new Interest.Context(List.of(), List.of()).observe(goal);
        assertEquals(List.of(1, 2), observations.concepts());
        assertEquals(1, observations.mixedConcepts());
        assertEquals(1, observations.sharedBinders());
        assertEquals(0, Interest.score(observations, new Interest.Weights(1, 0, 0, 0, 0, 0, 0, 0)));
        assertTrue(Interest.score(observations, Interest.Weights.defaults()) > 0);
    }

    @Test
    void structuralInstancesRequireOneConsistentSubstitution() {
        var repeated = new Equation(new Call(1, new Var(X), new Var(X)), new Var(X));
        var witness = new Succ(new Var(Y));
        assertTrue(Interest.instance(repeated, new Equation(witness, new Call(1, witness, witness))));
        assertFalse(Interest.instance(repeated, new Equation(witness, new Call(1, witness, new Var(Y)))));
    }

    @Test
    void batchRestoreChecksAllOrAdmitsNothing() throws Exception {
        var verifier = verifier(Config.defaults(0));
        var serial = new Corpus(verifier);
        var definition = new Definition(1, new Var(A), new Var(R));
        var expected = serial.submit(definition, temp.resolve("batch-serial"), 5000).decision();
        assertEquals(LeanVerifier.Status.VERIFIED, expected.status());
        var saved = new Corpus.Saved(definition, null, expected);
        var batch = new Corpus(verifier);
        assertEquals(1, batch.recheck(List.of(saved), temp.resolve("batch-ok"), 5000).declarations());
        assertEquals(serial.sources(), batch.sources());

        var falseEquation = new Equation(new Zero(), new Succ(new Zero()));
        var falseTheorem = new Theorem(1, falseEquation, new Refl(new Zero()));
        var rejected = new Corpus(verifier);
        assertThrows(java.io.IOException.class, () -> rejected.recheck(List.of(saved,
            new Corpus.Saved(null, falseTheorem, expected)), temp.resolve("batch-fail"), 5000));
        assertTrue(rejected.definitions().isEmpty());
        assertTrue(rejected.theorems().isEmpty());
    }

    @Test
    void incompleteOrDuplicateOutputFailsClosed() throws Exception {
        String report = """
            {"protocol":1,"declaration":"Genesis.t1","kind":"theorem","accepted":true,"dependencies":["Eq"],"axioms":[],"forbidden":[]}
            """.strip();
        String message = JsonFiles.JSON.writeValueAsString(Map.of("severity", "information", "pos", Map.of("line", 10),
            "data", "GENESIS_AUDIT " + report));
        assertEquals(LeanVerifier.Status.VERIFIED, interpret(List.of(message), 0).status());
        assertEquals(LeanVerifier.Status.UNKNOWN, interpret(List.of(message), 2).status());
        assertEquals(LeanVerifier.Status.UNKNOWN, interpret(List.of(message, message), 0).status());
        assertEquals(LeanVerifier.Status.UNKNOWN, interpret(List.of(), 0).status());
        assertEquals(LeanVerifier.Status.UNKNOWN, interpret(List.of("not JSON"), 0).status());
        String timeout = JsonFiles.JSON.writeValueAsString(Map.of("severity", "error", "pos", Map.of("line", 6),
            "data", "(deterministic) timeout"));
        assertEquals(LeanVerifier.Status.UNKNOWN, interpret(List.of(timeout), 1).status());
    }

    @Test
    void kernelRejectsInvalidProofAndCorpusOnlyPromotesAcceptedCandidates() throws Exception {
        var config = Config.defaults(0);
        var verifier = verifier(config);
        var corpus = new Corpus(verifier);
        var invalid = new Theorem(1, new Equation(new Zero(), new Succ(new Zero())), new Refl(new Zero()));
        var rejected = corpus.submit(invalid, temp.resolve("rejected"), 5000);
        assertEquals(LeanVerifier.Status.REJECTED, rejected.decision().status(), rejected.toString());
        assertTrue(corpus.theorems().isEmpty());

        var generated = DefinitionSearch.proposals(List.of()).stream()
            .filter(p -> DefinitionSearch.sample(p, new BoundedEvaluation(config, List.of())).varies())
            .findFirst().orElseThrow();
        var d = new Definition(1, generated.base(), generated.step());
        assertEquals(LeanVerifier.Status.VERIFIED, corpus.submit(d, temp.resolve("definition"), 5000).decision().status());
        assertEquals(List.of(d), corpus.definitions());

        Equation conjecture = new Equation(new Call(1, new Zero(), new Var(X)), new Var(X));
        var result = new ProofSearch(config, corpus.definitions(), corpus.theorems(), () -> false).prove(conjecture);
        assertInstanceOf(Induction.class, result.proof());
        var theorem = new Theorem(2, conjecture, result.proof());
        assertTrue(corpus.theorems().isEmpty());
        var accepted = corpus.submit(theorem, temp.resolve("theorem"), 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, accepted.decision().status(), accepted.toString());
        assertTrue(accepted.decision().dependencies().contains("Genesis.f1"));
        assertEquals(List.of(theorem), corpus.theorems());
    }

    @Test
    void kernelAuditorRejectsTransitiveContaminationAndUnapprovedAxioms() throws Exception {
        var verifier = verifier(Config.defaults(0));
        var forbidden = verifier.verify(temp.resolve("forbidden"), List.of(
            "def foreign : Nat := Nat.succ Nat.zero\n",
            "theorem shadow : U.z = U.z := (fun (_ : Nat) => Eq.refl U.z) foreign\n"),
            List.of("Genesis.shadow"), "Genesis.t1", "theorem",
            "theorem t1 : U.z = U.z := shadow\n", 5000);
        assertEquals(LeanVerifier.Status.REJECTED, forbidden.decision().status(), forbidden.toString());
        assertTrue(forbidden.decision().forbidden().contains("Genesis.foreign"));
        assertTrue(forbidden.decision().forbidden().contains("Nat.succ"));

        var axiom = verifier.verify(temp.resolve("axiom"), List.of("axiom pollution : U.z = U.s U.z\n"),
            List.of("Genesis.pollution"), "Genesis.t2", "theorem",
            "theorem t2 : U.z = U.s U.z := pollution\n", 5000);
        assertEquals(LeanVerifier.Status.REJECTED, axiom.decision().status(), axiom.toString());
        assertEquals(List.of("Genesis.pollution"), axiom.decision().axioms());
    }

    @Test
    void kernelAuditorRejectsTransitivePlaceholderThroughAllowlistedTheorem() throws Exception {
        var verifier = verifier(Config.defaults(0));
        var outcome = verifier.verify(temp.resolve("placeholder"), List.of(
            "theorem unfinished : U.z = U.s U.z := by sorry\n"),
            List.of("Genesis.unfinished"), "Genesis.t1", "theorem",
            "theorem t1 : U.z = U.s U.z := unfinished\n", 5000);
        assertEquals(LeanVerifier.Status.REJECTED, outcome.decision().status(), outcome.toString());
        assertTrue(outcome.decision().axioms().contains("sorryAx"), outcome.toString());
    }

    @Test
    void kernelAuditorRejectsUnsafeDefinition() throws Exception {
        var outcome = verifier(Config.defaults(0)).verify(temp.resolve("unsafe-definition"),
            List.of(), List.of(), "Genesis.unsafeValue", "definition",
            "unsafe def unsafeValue : U := U.z\n", 5000);
        assertEquals(LeanVerifier.Status.REJECTED, outcome.decision().status(), outcome.toString());
        assertTrue(outcome.decision().forbidden().contains("Genesis.unsafeValue"), outcome.toString());
    }

    @Test
    void rejectsUnapprovedVerifierFoundationAndAuditor() throws Exception {
        Path replacement = temp.resolve("lean");
        Files.writeString(replacement, "#!/bin/sh\nexit 0\n");
        assertTrue(replacement.toFile().setExecutable(true));
        var config = Config.defaults(0);
        assertThrows(java.io.IOException.class, () -> new LeanVerifier(replacement, audit(), foundation(), config));
        assertThrows(java.io.IOException.class, () ->
            new LeanVerifier(LeanVerifier.executable(), audit(), foundation() + "\n", config));
        assertThrows(java.io.IOException.class, () ->
            new LeanVerifier(LeanVerifier.executable(), audit() + "\n", foundation(), config));
    }

    @Test
    void partialDefinitionCannotBeVerified() throws Exception {
        var result = verifier(Config.defaults(0)).verify(temp.resolve("partial"),
            List.of(), List.of(), "Genesis.loop", "definition",
            "partial def loop (x : U) : U := loop x\n", 5000);
        assertNotEquals(LeanVerifier.Status.VERIFIED, result.decision().status());
    }

    @Test
    void realSubprocessTimeoutCannotPromote() throws Exception {
        var corpus = new Corpus(verifier(Config.defaults(0)));
        var result = corpus.submit(new Definition(1, new Var(A), new Var(R)), temp.resolve("timeout"), 0);
        assertEquals(LeanVerifier.Status.UNKNOWN, result.decision().status());
        assertEquals("verifier wall-clock timeout", result.decision().reason());
        assertTrue(corpus.definitions().isEmpty());
    }

    @Test
    void interruptedVerifierCannotAdmitCandidate() throws Exception {
        var corpus = new Corpus(verifier(Config.defaults(0)));
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var worker = Thread.ofPlatform().start(() -> {
            Thread.currentThread().interrupt();
            try {
                corpus.submit(new Definition(1, new Var(A), new Var(R)), temp.resolve("interrupted"), 5000);
            } catch (Exception interrupted) {
                failure.set(interrupted);
            }
        });
        worker.join();
        assertInstanceOf(InterruptedException.class, failure.get());
        assertTrue(corpus.definitions().isEmpty());
    }

    private static LeanVerifier.Decision interpret(List<String> lines, int exit) {
        return LeanVerifier.interpret(lines, exit, "Genesis.t1", "theorem", 5, 10);
    }

    private static LeanVerifier verifier(Config config) throws Exception {
        return new LeanVerifier(LeanVerifier.executable(), audit(), foundation(), config);
    }

    private static String audit() throws Exception {
        return Files.readString(Path.of("lean/Audit.lean"));
    }

    private static String foundation() throws Exception {
        return Files.readString(Path.of("lean/Foundation.lean"));
    }
}
