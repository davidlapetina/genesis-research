# v0.5.3 cross-carrier generalization

The construction grammar numbers constructors and generates recursive branches from their arities. Its simplest endomorphisms permute the two nullary tags and reconstruct compatible recursive branches. Its cross-carrier folds prefer matching constructor signatures and can project a recursive result if the target has no matching branch. The property proposer enumerates pairs of composable unary paths with a common output. This favors transport relationships expressible in those bounded paths and carries no external theorem corpus.

## Checked diagrams and parameterized proof

In I family 12, `c324` relates two paths from `c244` to `c100`, and `c468` relates two paths from `c388` to `c244`. These proofs use induction on their generated source types. They assert a universal relationship between maps and recursive endomorphisms across distinct carriers. They are more than closed relation witnesses or constructor-context consequences of an identity fold.

The generalizer compares proofs’ statement shapes and carrier signatures. After both diagrams pass admission, it instantiates a fixed abstraction rule for bounded composition depths. The rule abstracts over the carriers and all unary operations, and requires a separately stated pointwise equality rather than an implicit constructor or recursor. The conclusion composes the source and target endomorphisms twice. Lean checks the following exact schema.

```lean
theorem c500 (A B : Type) (f : A → A) (h : A → B) (g : B → B)
    (p : ∀ x : A, h (f x) = g (h x)) (x : A) :
    h (f (f x)) = g (g (h x)) :=
  Eq.trans (p (f x)) (congrArg g (p x))
```

The premise is a one-step equation and is distinct from the conclusion. The proof uses equality transitivity and congruence, with no reference to a generated constructor, induction principle, or unapproved axiom. The observation IDs `c324` and `c468` justify which abstraction template the generator attempted. The two concrete premise proofs are supplied in two separately named Lean instance certificates, including the counterfactual branch for `c517`. This mechanism learns which diagrams support a predefined proof constructor. It does not invent unrestricted higher-order laws.

## Transfer and ablation

At the next stage the trajectory adds `c532`, checks a new diagram `c612` and applies `c500` in `c660`. The exact application is `c500 c532 c388 c548 c564 c404 c612 x`. The native receipt includes both `Genesis.c500` and `Genesis.c612`. The two separately run I families reproducibly admit this same abstract statement and produce a later application with distinct carrier and operation definitions in each universe.

Each I run executed four schema-application trials covering three unique concrete premise diagrams. One witness branch was repeated later because the counterfactual proof never entered the selected corpus. The comparison withholds the schema-specific retrieval path and checks the ordinary monomorphic alternative proof on the same prefix and goal. **All eight withholding trials also passed Lean**, after 24 or 25 monomorphic proof steps per goal. Transfer is formally verified. An enabling effect under this bound is absent, and the study cannot attribute a resource improvement to schema use.

[Family 12 checked corpus](../runs/v053-comparison/I-12/evidence/Corpus.lean) · [Family 29 checked corpus](../runs/v053-comparison/I-29/evidence/Corpus.lean) · [Native parameterized proof](../runs/v053-comparison/I-12/evidence/state-25-action-0/Candidate.lean) · [Full branch receipts](../runs/v053-comparison/I-12/evidence/study.json)
