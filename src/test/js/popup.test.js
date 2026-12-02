const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

function setup(reduced = false, closeOnClick = false) {
	const handlers = {};
	const button = { addEventListener(type, cb) { handlers.close = cb; } };
	const classes = new Set();
	const dialog = {
		open: false,
		classList: {
			add: (name) => classes.add(name), remove: (name) => classes.delete(name),
			contains: (name) => classes.has(name)
		},
		showModal() { this.open = true; },
		close() { this.open = false; },
		getBoundingClientRect() {},
		hasAttribute: (name) => name === 'data-popup-close-on-click' && closeOnClick,
		querySelectorAll: () => [button],
		addEventListener(type, cb) { handlers[type] = cb; }
	};
	const link = {
		dataset: { popup: 'legal' },
		setAttribute(name, value) { this[name] = value; },
		addEventListener(type, cb) { handlers.link = cb; }
	};
	let nextFrame;
	let timer;
	const document = {
		querySelectorAll: (selector) => selector === 'dialog.site-popup' ? [dialog] : [link],
		getElementById: () => dialog
	};
	const window = { matchMedia: () => ({ matches: reduced }) };
	const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/popup.js'), 'utf8');
	vm.runInNewContext(source, {
		document, window,
		requestAnimationFrame: (cb) => { nextFrame = cb; return 1; },
		cancelAnimationFrame: () => { nextFrame = null; },
		setTimeout: (cb) => { timer = cb; return 1; }, clearTimeout: () => { timer = null; }
	});
	return { handlers, dialog, link, window, frame: () => nextFrame?.(), timeout: () => timer?.() };
}

test('popup animates open and remains modal until the close transition ends', () => {
	const { handlers, dialog, frame, link } = setup();
	let prevented = false;
	handlers.link({ button: 0, preventDefault() { prevented = true; } });
	assert.equal(prevented, true);
	assert.equal(link['aria-haspopup'], 'dialog');
	assert.equal(dialog.open, true);
	frame();
	assert.equal(dialog.classList.contains('is-open'), true);
	handlers.close();
	assert.equal(dialog.open, true);
	assert.equal(dialog.classList.contains('is-open'), false);
	let cancelPrevented = false;
	handlers.cancel({ preventDefault() { cancelPrevented = true; } });
	assert.equal(cancelPrevented, true);
	assert.equal(dialog.open, true);
	handlers.transitionend({ target: dialog, propertyName: 'opacity' });
	assert.equal(dialog.open, false);
});

test('reduced motion closes immediately and modified clicks follow the link', () => {
	const { handlers, dialog, frame } = setup(true);
	let prevented = false;
	handlers.link({ button: 0, ctrlKey: true, preventDefault() { prevented = true; } });
	assert.equal(prevented, false);
	handlers.link({ button: 0, preventDefault() {} });
	frame();
	handlers.close();
	assert.equal(dialog.open, false);
});

test('reopening during close cancels the pending close', () => {
	const { handlers, dialog, frame, window, timeout } = setup();
	window.siteDialogs.open(dialog);
	frame();
	handlers.close();
	window.siteDialogs.open(dialog);
	frame();
	timeout();
	assert.equal(dialog.open, true);
	assert.equal(dialog.classList.contains('is-open'), true);
});

test('legal popup closes on clicks inside or on the backdrop without blocking links', () => {
	for (const target of ['content', 'link', 'backdrop']) {
		const { handlers, dialog, frame, window } = setup(false, true);
		window.siteDialogs.open(dialog);
		frame();
		handlers.click({ target });
		assert.equal(dialog.open, true);
		assert.equal(dialog.classList.contains('is-open'), false);
		handlers.transitionend({ target: dialog, propertyName: 'opacity' });
		assert.equal(dialog.open, false);
	}
});

test('other popups do not close on arbitrary clicks', () => {
	const { handlers } = setup();
	assert.equal(handlers.click, undefined);
});
