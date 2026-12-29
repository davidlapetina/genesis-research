const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

const report = process.argv[2]
const html = fs.readFileSync(report, 'utf8')
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1]
const data = JSON.parse(script.match(/^const data = (.*);$/m)[1])
const make = tag => ({
  tag, children: [], value: '', textContent: '',
  append(...nodes) { this.children.push(...nodes) },
  replaceChildren(...nodes) { this.children = nodes },
})
const ids = new Map(Array.from(html.matchAll(/\bid="([^"]+)"/g), match => [match[1], make(match[1])]))
ids.get('level').value = 'all'
vm.runInNewContext(script, {
  document: { createElement: make, getElementById: id => ids.get(id) },
  Option: function (label, value) { return { label, value } },
})
assert.equal(ids.get('rows').children.length, data.cohorts.development.length)
ids.get('level').value = '4'
ids.get('level').onchange()
assert.equal(ids.get('rows').children.length, data.cohorts.development.filter(row => row.level === 4).length)
ids.get('level').value = 'all'
ids.get('cohort').value = 'unplanted'
ids.get('cohort').onchange()
assert.equal(ids.get('rows').children.length, data.cohorts.unplanted.length)
assert.equal(ids.get('experience').children.length, Object.keys(data.cohorts).length)
assert(data.trials.some(trial => trial.arm === 'trained-neural' && trial.attempts.some(attempt => attempt.proof)))
const items = Object.values(data.cohorts).flat().concat(Object.values(data.experience),
  data.trials.flatMap(trial => trial.attempts))
let certificates = 0
for (const item of items) {
  if (!item.href) continue
  const certificate = fs.readFileSync(path.resolve(path.dirname(report), item.href))
  assert.equal(require('node:crypto').createHash('sha256').update(certificate).digest('hex'), item.audit.sourceSha256)
  certificates++
}
assert(certificates > 100)
console.log(`Rendered cohort filters, proof trees, and ${certificates} authenticated Lean submissions.`)
