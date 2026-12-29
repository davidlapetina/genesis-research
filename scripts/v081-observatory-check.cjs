const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const report = process.argv[2]
const html = fs.readFileSync(report,'utf8')
const [, source, script] = html.match(/<script id="data" type="application\/json">([\s\S]*?)<\/script>\s*<script>([\s\S]*?)<\/script>/)
const data = JSON.parse(source)
const make = tag => ({
  tag, children: [], textContent: '', value: '', handlers: {},
  append(node) { this.children.push(node) },
  replaceChildren() { this.children = [] },
  addEventListener(event, callback) { this.handlers[event] = callback },
})
const ids = new Map(['data','totals','world','reason','count','rows','reuse'].map(id=>[id,make(id)]))
ids.get('data').textContent = source
vm.runInNewContext(script,{
  document: { createElement: make, getElementById: name => ids.get(name), querySelector: name => ids.get(name.slice(1)) },
})
assert.equal(data.rows.length,14)
assert.equal(ids.get('rows').children.length,14)
assert.equal(data.rows.flatMap(row=>row.sources).length,28)
assert(data.rows.every(row=>!('available' in row) && row.sources.every(s=>s.residual)))
ids.get('world').value='80811'
ids.get('world').handlers.change()
assert.equal(ids.get('rows').children.length,4)
ids.get('world').value=''
ids.get('reason').value='SHALLOW_ARGUMENT_REPRESENTATIVE_OMITTED'
ids.get('reason').handlers.change()
assert.equal(ids.get('rows').children.length,7)
function hasTree(nodes){
  return nodes.some(n=>n.className==='tree'||hasTree(n.children))
}
assert(hasTree(ids.get('rows').children))
const links=new Set()
function visit(value) {
  if (!value || typeof value !== 'object') return
  if (value.certificateHref) {
    const file=path.resolve(path.dirname(report),value.certificateHref)
    assert(fs.statSync(file).isFile())
    links.add(file)
  }
  for(const node of Object.values(value)) visit(node)
}
visit(data)
assert.equal(links.size,data.summary.nativeSubmissions)
console.log(JSON.stringify({targets:data.rows.length,expressions:28,filters:2,certificateLinks:links.size}))
