const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

test('admin menu animates closing and can be reopened before it finishes', async () => {
	const handlers = {};
	const classes = new Set();
	const fields = new Map();
	const menu = {
		hidden: true,
		classList: { add: (x) => classes.add(x), remove: (x) => classes.delete(x), contains: (x) => classes.has(x) },
		setAttribute() {}, getBoundingClientRect() {}, contains: () => false,
		addEventListener(type, cb) { handlers['menu-' + type] = cb; },
		querySelector(selector) {
			if (!fields.has(selector)) fields.set(selector, { style: {}, addEventListener() {} });
			return fields.get(selector);
		}
	};
	const box = {
		setAttribute() {}, addEventListener(type, cb) { handlers['box-' + type] = cb; }
	};
	const document = {
		head: { appendChild() {} }, body: { appendChild() {} },
		getElementById: () => box, createElement: (tag) => tag === 'style' ? {} : menu,
		addEventListener(type, cb) { handlers['document-' + type] = cb; }
	};
	let frame;
	let timer;
	const window = { matchMedia: () => ({ matches: false }) };
	const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/user-menu.js'), 'utf8');
	vm.runInNewContext(source, {
		document, window, fetch: async () => ({ ok: true, json: async () => ({ name: 'Admin' }) }),
		requestAnimationFrame: (cb) => { frame = cb; return 1; }, cancelAnimationFrame: () => { frame = null; },
		setTimeout: (cb) => { timer = cb; return 1; }, clearTimeout: () => { timer = null; }
	});
	await new Promise((resolve) => setImmediate(resolve));
	handlers['box-click']({ stopPropagation() {} });
	frame();
	assert.equal(classes.has('is-open'), true);
	handlers['document-click']();
	assert.equal(menu.hidden, false);
	assert.equal(classes.has('is-open'), false);
	handlers['box-click']({ stopPropagation() {} });
	frame();
	if (timer) timer();
	assert.equal(menu.hidden, false);
	assert.equal(classes.has('is-open'), true);
	handlers['document-click']();
	handlers['menu-transitionend']({ target: menu, propertyName: 'opacity' });
	assert.equal(menu.hidden, true);
});
