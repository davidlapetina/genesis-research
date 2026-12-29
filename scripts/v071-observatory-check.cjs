const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')

const report = process.argv[2]
const html = fs.readFileSync(report, 'utf8')
const [, source, script] = html.match(/<script id="data" type="application\/json">([\s\S]*?)<\/script>\s*<script>([\s\S]*?)<\/script>/)
const data = JSON.parse(source)
assert(data.episodes.length > 0)
assert(data.summary.memory.length > 0)
const ids = new Map()
const make = tag => ({
  tag, children: [], textContent: '', value: '', handlers: {},
  append(node) { this.children.push(node) },
  replaceChildren() { this.children = [] },
  addEventListener(event, callback) { this.handlers[event] = callback },
})
for (const name of ['data', 'levels', 'role', 'mechanism', 'status', 'count', 'episodes', 'memory', 'transfers']) {
  ids.set(name, make(name))
}
ids.get('data').textContent = source
vm.runInNewContext(script, {
  document: { createElement: make, getElementById: name => ids.get(name), querySelector: name => ids.get(name.slice(1)) },
})
assert.equal(ids.get('levels').children.length, 3)
assert.equal(ids.get('episodes').children.length, data.episodes.length)
for (const [field, property] of [['role','role'], ['status','status']]) {
  const selector = ids.get(field)
  const expected = data.episodes[0][property]
  selector.value = expected
  selector.handlers.change()
  assert.equal(ids.get('episodes').children.length, data.episodes.filter(x => x[property] === expected).length)
  selector.value = ''
}
const counted = new Set()
function visit(value) {
  if (!value || typeof value !== 'object') return
  if (value.certificateHref) {
    const file = path.resolve(path.dirname(report), value.certificateHref)
    assert(fs.statSync(file).isFile())
    counted.add(file)
  }
  for (const child of Object.values(value)) visit(child)
}
visit(data)
assert(counted.size > 0)
assert(data.episodes.every(ep => ['train','validation'].includes(ep.role) && !('visible' in ep)))
console.log(JSON.stringify({ rendered: data.episodes.length, certificates: counted.size,
  memoryArms: data.summary.memory.length, tracks: ids.get('levels').children.length }))
