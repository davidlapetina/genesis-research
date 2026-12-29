package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;
import static org.junit.jupiter.api.Assertions.*;

final class ProofFirst09Test {
    @TempDir Path temp;

    @Test void allCurriculumLevelsProduceScopedProgramsAndHideWitnesses() {
        var world = ProofFirst09.world(90101);
        var lemma = world.lemma();
        var library = new java.util.ArrayList<>(world.definitions());
        library.add(new Concept.Proposal(901002, new Theorem(lemma.goal(),
            inspect(new Context(library), lemma.goal(), lemma.program()).proof()), List.of()));
        var context = new Context(library);
        var random = new Random(642);
        for (int i = 0; i < 100; i++) {
            var candidate = ProofFirst09.generate(random, world, 1 + i % 5);
            var derivation = candidate.derivation();
            var state = inspect(context, derivation.goal(), derivation.program());
            assertNotNull(state.proof(), derivation::toString);
            assertFalse(examples(context, derivation.goal(), derivation.program()).isEmpty());
            assertFalse(inspect(context, derivation.goal(), List.of()).legal().contains(I1));
            if (candidate.level() == 4) {
                assertNotNull(candidate.witness());
                assertEquals("CONSTRUCTED_SUBTERM", ProofCampaign09.witnessClass(derivation.goal(), candidate.witness()));
            }
        }
        var wrapped = new All(Typed.U, new Some(Typed.U, new Both(
            atom(new Typed.Variable(1), zero()), atom(new Typed.Variable(0), new Typed.Variable(1)))));
        assertEquals("EQUALITY_OBLIGATION_WRAPPER", ProofCampaign09.witnessClass(wrapped, zero()));
    }

    @Test void rejectsFalseReflexivityAndOutOfScopeWitness() {
        var impossible = atom(zero(), succ(zero()));
        assertFalse(inspect(empty(), impossible, List.of()).legal().contains(REFL));
        assertTrue(inspect(empty(), impossible, List.of(REFL)).invalid());
        var goal = new Some(Typed.U, atom(new Typed.Variable(0), zero()));
        assertFalse(inspect(empty(), goal, List.of(EXISTS)).legal().contains(I0));
        assertTrue(inspect(empty(), goal, List.of(EXISTS, I0, REFL)).invalid());
        assertNull(inspect(empty(), goal, List.of(EXISTS, ZERO)).proof());
        assertNotNull(inspect(empty(), goal, List.of(EXISTS, ZERO, REFL)).proof());
    }

    @Test void auditedInductionAndWitnessUseTheUnchangedTrustBoundary() throws Exception {
        Assumptions.assumeTrue(Files.isExecutable(LeanVerifier.executable()));
        var verifier = ObservationStudy.verifier();
        var corpus = new Corpus(verifier);
        var world = ProofFirst09.world(90101);
        for (var operation : world.definitions()) {
            assertEquals(LeanVerifier.Status.VERIFIED, corpus.submit(operation, temp.resolve(operation.name()), 4000).decision().status());
        }
        var lemma = world.lemma();
        var proof = inspect(new Context(corpus.concepts()), lemma.goal(), lemma.program()).proof();
        var basis = corpus.submit(new Concept.Proposal(901002, new Theorem(lemma.goal(), proof), List.of()),
            temp.resolve("lemma"), 4000);
        assertEquals(LeanVerifier.Status.VERIFIED, basis.decision().status());
        assertTrue(basis.decision().dependencies().contains("Genesis.U.rec"));
        for (int level : List.of(4, 5)) {
            var goal = ProofFirst09.generate(new Random(318), world, level).derivation();
            var compiled = inspect(new Context(corpus.concepts()), goal.goal(), goal.program()).proof();
            var receipt = corpus.forkVerifiedPrefix().submit(new Concept.Proposal(901010,
                new Theorem(goal.goal(), compiled), List.of()), temp.resolve("level-" + level), 4000);
            assertEquals(LeanVerifier.Status.VERIFIED, receipt.decision().status());
            assertTrue(receipt.decision().axioms().isEmpty());
            if (level == 5) assertTrue(receipt.decision().dependencies().contains("Genesis.c901002"));
        }
    }
}
