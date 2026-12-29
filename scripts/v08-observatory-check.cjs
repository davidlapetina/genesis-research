const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const report = process.argv[2]
const html = fs.readFileSync(report, 'utf8')
const [, source, script] = html.match(/<script id="data" type="application\/json">([\s\S]*?)<\/script>\s*<script>([\s\S]*?)<\/script>/)
const data = JSON.parse(source)
const make = tag => ({
  tag, children: [], textContent: '', value: '', handlers: {},
  append(node) { this.children.push(node) },
  replaceChildren() { this.children = [] },
  addEventListener(event, callback) { this.handlers[event] = callback },
})
const ids = new Map(['data','metrics','world','arm','mode','status','concepts','epochs'].map(id=>[id,make(id)]))
ids.get('data').textContent = source
vm.runInNewContext(script, {
  document: { createElement: make, getElementById: name => ids.get(name), querySelector: name => ids.get(name.slice(1)) },
})
assert.equal(ids.get('metrics').children.length, 8)
assert.equal(ids.get('epochs').children.length, 5)
assert(ids.get('concepts').children.length > 0)
ids.get('arm').value = 'A'
ids.get('arm').handlers.change()
assert.equal(ids.get('epochs').children.length, 5)
assert.equal(ids.get('concepts').children.length, 0)
const files = new Set()
function visit(value) {
  if (!value || typeof value !== 'object') return
  if (value.certificateHref) {
    const file = path.resolve(path.dirname(report), value.certificateHref)
    assert(fs.statSync(file).isFile())
    files.add(file)
  }
  for(const node of Object.values(value)) visit(node)
}
visit(data)
assert(data.trajectories.every(t=>t.family<80900))
assert(files.size>0)
console.log(JSON.stringify({trajectories:data.trajectories.length,certificates:files.size,filters:3}))
