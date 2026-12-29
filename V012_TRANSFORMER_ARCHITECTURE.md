# v0.12 generative transformer

The decoder uses causal multi-head self-attention, residual blocks, learned position and token embeddings, and a joint next-token objective. The primary model has width 144, four blocks and four heads. It contains 1,050,048 trainable parameters and was randomly initialized from the registered seed. Training uses DJL and native CPU PyTorch.

The 94-token grammar distinguishes the environment profile, logical and term constructors, bound variable indices, and executable proof actions. The complete input proposition and its hypotheses appear in prefix AST order. The exact proof context is restored from the independently verified lineage. The proof interpreter derives pending obligations and checks scopes from the prefix and context. There are no separate per-token obligation embeddings in this implementation. Known theorem references are represented by their checked program slots and environment profile.

The decoder emits complete program tokens, intermediate expressions and candidate statement tokens. Pure decoding masks only the lexical proof vocabulary. An independent interpreter checks its typed prefix and supplies no missing proof. The development statement-only sample produced 15 well-typed unproved candidates from 32 draws. The remaining 17 were invalid or incomplete. Well-formed statements earn no proof credit.

The 5M and 20M variants keep the same decoder, data representation and depth at widths 320 and 640. The 20M variant was a hardware profile. v0.11 remains available as a frozen graph reference in its original fragment. This expanded typed grammar did not qualify an input-compatible v0.11 comparison. [Fit registration](V012_TRAINING_REGISTRATION.md) · [Capacity registration](V012_CAPACITY_REGISTRATION.md)
