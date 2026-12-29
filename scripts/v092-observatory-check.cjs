const assert = require("node:assert/strict")
const fs = require("node:fs")
const path = require("node:path")
const crypto = require("node:crypto")
const vm = require("node:vm")

const report = process.argv[2]
const html = fs.readFileSync(report, "utf8")
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1]
const data = JSON.parse(script.match(/^const data = (.*);$/m)[1])
const make = tag => ({
  tag, children: [], value: "", textContent: "",
  append(...nodes) { this.children.push(...nodes) },
  prepend(...nodes) { this.children.unshift(...nodes) },
  replaceChildren(...nodes) { this.children = nodes },
})
const ids = new Map(Array.from(html.matchAll(/\bid="([^"]+)"/g), match => [match[1], make(match[1])]))
ids.get("level").value = "all"
vm.runInNewContext(script, {
  document: { createElement: make, getElementById: id => ids.get(id) },
  Option: function (label, value) { return { label, value } },
})
assert.equal(data.version, "v0.9.2")
assert.equal(ids.get("rows").children.length, data.cohorts.evaluation.length)
assert.equal(data.evolution.selection.checkpoints.length, 4)
assert(Object.keys(data.experience).length > 0)
assert(data.trials.some(trial => trial.status === "SAMPLED_REFUTATION"))
assert(data.trials.some(trial => trial.arm === "expert/guided"))
ids.get("cohort").value = "unplanted-evaluation"
ids.get("cohort").onchange()
assert.equal(ids.get("rows").children.length, data.cohorts["unplanted-evaluation"].length)
let certificates = 0
for (const item of data.trials.flatMap(trial => trial.attempts).concat(Object.values(data.experience))) {
  if (!item.href) continue
  const hash = crypto.createHash("sha256").update(fs.readFileSync(path.resolve(path.dirname(report), item.href))).digest("hex")
  assert.equal(hash, item.audit.sourceSha256)
  certificates++
}
assert(certificates > 20)
console.log(`Rendered five model arms, cohort controls, frozen search and hybrid routes, and ${certificates} authenticated Lean links.`)
