package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class MultiGoalProofTest {
    @TempDir Path temp;

    @Test
    void inductionUsesIndependentScopedObligationsAndChecksTheOriginalTheorem() throws Exception {
        var type = new Concept.Proposal(1, new Data(List.of(List.of(), List.of(), List.of(SELF), List.of(SELF, SELF))), List.of());
        var function = new Concept.Proposal(2, StructuralGrammar.fold(new Context(List.of(type)), 1, 1, 1), List.of());
        var definitions = List.of(type, function);
        var context = new Context(definitions);
        var x = new Variable(0);
        var statement = new Statement(List.of(1), new Equality(Parametric.call(2, Parametric.call(2, x)), x), List.of(), 0);
        var environment = new MultiGoalProof(context, statement, 64);
        var initial = environment.initial();
        var initialMenu = menu(environment, initial);
        int induction = slot(initialMenu, MultiGoalProof.Kind.INDUCTION);
        var split = environment.advance(initial, initialMenu, induction);
        assertEquals(4, split.open().size());
        assertEquals(List.of(0, 0, 1, 2), split.open().stream().map(g -> g.hypotheses().size()).toList());
        assertNotEquals(split.open().get(2).hypotheses().getFirst().scope(), split.open().get(3).hypotheses().getFirst().scope());
        assertThrows(IllegalArgumentException.class, () -> environment.advance(split, initialMenu, induction));
        assertThrows(IllegalArgumentException.class, () -> environment.certificate(split));
        var foreign = new MultiGoalProof(context, statement, 64);
        assertThrows(IllegalArgumentException.class, () -> foreign.offer(split, new ProofEnvironment.Work(4096)));

        var graph = InductionGraph.make(environment, split, menu(environment, split), 4096);
        assertEquals(4, graph.goalRoots().size());
        assertEquals(graph.actionRoots().size(), graph.mask().size());
        assertEquals(3L, graph.nodes().stream().filter(n -> n.kind().equals("induction-hypothesis")).count());
        var reference = new TypedProofSearch(context, 1536, () -> false, true).prove(statement);
        var replay = InductionReplay.replay(environment, reference.proof(), 4096);
        assertNull(replay.blocker());
        check("positive", definitions, statement, environment.certificate(replay.state()));

        var original = (Eliminate) reference.proof();
        var branches = new ArrayList<>(original.branches());
        var base = branches.getFirst();
        branches.set(0, new Branch(base.fields(), base.hypotheses(), new Hypothesis(0)));
        var invalid = new Eliminate(original.sort(), original.variable(), original.motive(), branches);
        assertThrows(java.io.IOException.class, () -> check("out-of-scope", definitions, statement, invalid));
        var badMotive = new Eliminate(original.sort(), original.variable(),
            new Equality(new Variable(7), new Variable(7)), original.branches());
        assertThrows(java.io.IOException.class, () -> check("bad-motive", definitions, statement, badMotive));
    }

    @Test
    void finiteCaseAnalysisBuildsNoInductionHypotheses() throws Exception {
        var type = new Concept.Proposal(1, new Data(List.of(List.of(), List.of())), List.of());
        var operation = new Concept.Proposal(2, StructuralGrammar.fold(new Context(List.of(type)), 1, 1, 1), List.of());
        var declarations = List.of(type, operation);
        var context = new Context(declarations);
        var x = new Variable(0);
        var goal = new Statement(List.of(1), new Equality(Parametric.call(2, Parametric.call(2, x)), x), List.of(), 0);
        var environment = new MultiGoalProof(context, goal, 12);
        var initial = environment.initial();
        var available = menu(environment, initial);
        assertTrue(available.actions().stream().noneMatch(a -> a.kind() == MultiGoalProof.Kind.INDUCTION));
        var cases = environment.advance(initial, available, slot(available, MultiGoalProof.Kind.CASES));
        assertEquals(2, cases.open().size());
        assertTrue(cases.open().stream().allMatch(g -> g.hypotheses().isEmpty()));
        var proof = InductionSearch.search(environment, cases, 32, 4096, 0).proof();
        assertNotNull(proof);
        check("finite-cases", declarations, goal, proof);
    }

    @Test
    void conditionalLemmaCreatesTypedPremiseAndDependentPremisesBlockInduction() throws Exception {
        var x = new Variable(0);
        var y = new Variable(1);
        var successor = new Constructor(U, 1, List.of(new Variable(2)));
        var conditions = List.of(new Equality(x, y));
        var target = new Equality(new Constructor(U, 1, List.of(x)), new Constructor(U, 1, List.of(y)));
        var statement = new Statement(List.of(U, U), target, conditions, 0);
        var reference = new Congruence(U, 2, successor, new Hypothesis(0));
        var lemma = new Concept.Proposal(1, new Claim(statement, reference), List.of());
        var context = new Context(List.of(lemma));
        var environment = new MultiGoalProof(context, statement, 12);
        var initial = environment.initial();
        var first = menu(environment, initial);
        assertTrue(first.actions().stream().noneMatch(a -> a.kind() == MultiGoalProof.Kind.INDUCTION));
        var pending = environment.advance(initial, first, slot(first, MultiGoalProof.Kind.APPLY_LEMMA));
        assertEquals(conditions.getFirst(), pending.open().getFirst().statement().goal());
        var second = menu(environment, pending);
        var reflexive = environment.advance(pending, second, slot(second, MultiGoalProof.Kind.PREMISE));
        var closed = environment.advance(reflexive, menu(environment, reflexive), 0);
        check("conditional", List.of(lemma), statement, environment.certificate(closed));
        var untied = new Statement(List.of(U, 1), target, conditions, 0);
        assertThrows(RuntimeException.class, () -> new MultiGoalProof(context, untied, 12));
    }

    private static MultiGoalProof.Menu menu(MultiGoalProof environment, MultiGoalProof.State state) {
        return environment.offer(state, new ProofEnvironment.Work(4096));
    }

    private static int slot(MultiGoalProof.Menu menu, MultiGoalProof.Kind kind) {
        for (int i = 0; i < menu.actions().size(); i++) if (menu.actions().get(i).kind() == kind) return i;
        throw new AssertionError("Missing " + kind);
    }

    private void check(String label, List<Concept.Proposal> definitions, Statement statement, Proof proof) throws Exception {
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
        var declarations = definitions.stream().map(p -> new LeanVerifier.Declaration("Genesis." + p.name(), p.kind(),
            Concept.lean(p), null)).toList();
        var examples = new ArrayList<LeanVerifier.Declaration>();
        var check = InductionStudy.candidate(statement, proof, examples);
        assertEquals(LeanVerifier.Status.VERIFIED, verifier.checkExercises(temp.resolve(label), declarations, examples, 8000)
            .roots().get(check.root()).status());
    }
}
