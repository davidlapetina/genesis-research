# v0.11 structured mathematical model

The Java 21 learner uses DJL and native CPU PyTorch. It starts from random weights. It builds a scoped graph with nodes for the full input AST, premise roots, pending obligations, local binders and available theorem statements. Each node contributes separate own-node, AST-parent and binding-edge channels. Learned projections combine typed neighborhood features, pool grouped graph features and drive four masked heads.

- The strategy head ranks the proof rule.
- The premise head predicts a scoped candidate slot.
- The operand head scores a typed term template with a variable or constructor base and a bounded unary spine. This is a small term construction language.
- The value head predicts whether the grounded solver produces a candidate within a fixed work cap on an independently verified scoped problem. A censored budget label does not mean the underlying mathematical statement is false.

The finite pooled representation loses distinctions among some ASTs and variable relationships. All inputs are read, but the learned embedding is not an injective representation of the entire graph. The development proof run interfaces only the premise and operand heads with the grounded resolver. Strategy and value usefulness beyond the supervised diagnostics remain unmeasured.

Primary fits compared 108,494 and 985,510 parameters. The separately registered extension compared a same-size edge-channel ablation and a 4,712,574-parameter network. At 1,024 updates, the large arm reached combined validation loss 4.591 versus 4.911 for the medium arm. The small relation-aware and edge-ablated arms recorded 5.211 and 5.246. Relation-aware strategy and premise counts improved slightly, with a lower operand count in this seed. The large extension did not change the selected proof-guidance policy. [Training curves](runs/v011-grounded/analysis.json) · [Capacity extension](V011_CAPACITY_EXTENSION.md)
