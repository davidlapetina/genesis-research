const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = process.argv[2];
const html = fs.readFileSync(source, 'utf8');
const payload = html.match(/<script type="application\/json" id="study">([\s\S]*?)<\/script>/)[1];
const app = html.match(/<script>([\s\S]*?)<\/script>/)[1];
const parsed = JSON.parse(payload);
class Element {
  constructor(tagName) {
    this.tagName = tagName;
    this.children = [];
    this.handlers = {};
    this.value = '';
  }
  append(node) { this.children.push(node); }
  set textContent(value) { this.text = value; }
  get textContent() { return [this.text, ...this.children.map(n => n.textContent)].filter(Boolean).join(' '); }
  addEventListener(name, callback) { this.handlers[name] = callback; }
  querySelectorAll(tag) { return this.children.filter(n => n.tagName === tag).concat(this.children.flatMap(n => n.querySelectorAll(tag))); }
  replaceChildren() { this.children = []; this.text = ''; }
  setAttribute(name, value) { this[name] = value; }
  removeAttribute(name) { delete this[name]; }
}
const elements = Object.fromEntries(['study','episodes','details','kind','outcome','query','gates'].map(id=>[id,new Element('div')]));
elements.study.textContent = payload;
vm.runInNewContext(app, { document: { getElementById: id => elements[id], createElement: name => new Element(name) } });
assert.equal(elements.episodes.children.length, parsed.episodes.length);
assert.match(elements.gates.textContent,/Training closed/);
elements.kind.value = 'Withholding';
elements.kind.handlers.input();
assert.equal(elements.episodes.children.length, 8);
assert.match(elements.details.textContent,/Withheld lemma/);
elements.kind.value = 'Prospective';
elements.outcome.value = 'PROOF_ENABLING';
elements.query.value = '7013';
elements.query.handlers.input();
assert.ok(elements.episodes.children.length > 0);
for (const button of elements.episodes.children) {
  button.handlers.click();
  const links = elements.details.querySelectorAll('a');
  for (const link of links) assert.ok(fs.existsSync(path.resolve(path.dirname(source),link.href)),link.href);
  if (elements.details.textContent.includes('Subsequent goals in this family')) {
    assert.match(elements.details.textContent,/Complete intervention/);
    elements.query.value = 'NONEXISTENT_GOAL';
    elements.query.handlers.input();
    assert.match(elements.details.textContent,/No episodes match/);
    console.log('Invention Observatory filters, candidate details, downstream details and certificate links passed.');
    process.exit(0);
  }
}
assert.fail('Expected a 7013 downstream intervention');
