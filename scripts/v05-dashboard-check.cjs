const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');

class Element {
  constructor(name) { this.name = name; this.children = []; this.attributes = {}; this.style = {}; this.value = ''; }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.children = children; }
  setAttribute(key, value) { this.attributes[key] = value; }
}
const elements = new Map();
const document = {
  createElement: name => new Element(name),
  getElementById: name => { if (!elements.has(name)) elements.set(name,new Element(name)); return elements.get(name); }
};
const walk = el => [el, ...el.children.flatMap(walk)];
const html = fs.readFileSync(process.argv[2], 'utf8');
const source = html.match(/<script>([\s\S]*)<\/script>/)[1];
const context = vm.createContext({document});
vm.runInContext(source, context);
assert.equal(elements.get('tabs').children.length, 5);
const search = walk(elements.get('view')).find(el => el.id === 'search');
search.value = 'Genesis.t6';
search.oninput();
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'Genesis.t6'));
elements.get('tabs').children[1].onclick();
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'Upstream dependencies'));
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'Downstream discoveries'));
elements.get('tabs').children[2].onclick();
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'Rediscovery timeline'));
elements.get('tabs').children[3].onclick();
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'Policy and learning history'));
elements.get('tabs').children[4].onclick();
assert.ok(walk(elements.get('view')).some(el => el.textContent === 'External comparison provenance'));
console.log('Catalog search, lineage view, mathematics, AI evolution and integrity controls passed');
