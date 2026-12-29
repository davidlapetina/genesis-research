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
  replaceChildren(...nodes) { this.children = nodes },
})
const ids = new Map(Array.from(html.matchAll(/\bid="([^"]+)"/g), match => [match[1], make(match[1])]))
ids.get("level").value = "all"
vm.runInNewContext(script, {
  document: { createElement: make, getElementById: id => ids.get(id) },
  Option: function (label, value) { return { label, value } },
})
assert.equal(data.version, "v0.9.1")
assert.equal(new Set(data.trials.map(t => t.arm)).size, 7)
assert.equal(ids.get("rows").children.length, data.cohorts.development.length)
ids.get("level").value = "4"
ids.get("level").onchange()
assert.equal(ids.get("rows").children.length, data.cohorts.development.filter(row => row.level === 4).length)
ids.get("level").value = "all"
ids.get("cohort").value = "unplanted"
ids.get("cohort").onchange()
assert.equal(ids.get("rows").children.length, data.cohorts.unplanted.length)
const hybrid = data.trials.filter(t => t.arm === "hybrid").flatMap(t => t.attempts)
assert(hybrid.some(a => a.origin === "hybrid-symbolic"))
assert(hybrid.some(a => a.origin === "neural-best-first"))
assert(data.trials.some(t => t.arm === "guided" && t.attempts.some(a => a.modelTokens > 0)))
let authenticated = 0
for (const item of Object.values(data.cohorts).flat().concat(data.trials.flatMap(t => t.attempts))) {
  if (!item.href) continue
  const hash = crypto.createHash("sha256").update(fs.readFileSync(path.resolve(path.dirname(report), item.href))).digest("hex")
  assert.equal(hash, item.audit.sourceSha256)
  authenticated++
}
assert(authenticated > 18)
console.log(`Rendered seven controls, cohort and level controls, separate hybrid routes and ${authenticated} authenticated Lean submissions.`)
