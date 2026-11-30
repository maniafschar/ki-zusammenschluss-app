const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

function setup(showModal = true) {
	const listeners = {};
	const link = {
		href: '/ai/referenzen/42',
		setAttribute(name, value) { this[name] = value; },
		addEventListener(name, callback) { listeners[name] = callback; },
		querySelector(selector) {
			return selector === '.referenz-card-title'
				? { textContent: 'Pilot' }
				: { content: { cloneNode: () => 'Projektinhalt' } };
		}
	};
	const dialog = { close() { this.open = false; } };
	if (showModal) dialog.showModal = function () { this.open = true; };
	const title = {};
	const content = { replaceChildren(value) { this.value = value; } };
	const pageLink = {};
	const close = { addEventListener(name, callback) { listeners.close = callback; } };
	const elements = {
		'referenz-dialog': dialog, 'referenz-dialog-title': title,
		'referenz-inhalt': content, 'referenz-seitenlink': pageLink, 'referenz-schliessen': close
	};
	const document = {
		getElementById: (id) => elements[id],
		querySelectorAll: () => [link]
	};
	const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/index.js'), 'utf8');
	vm.runInNewContext(source.slice(source.indexOf('(function referenzDialog()'), source.indexOf('\nstartBooking();')),
		{ document });
	return { listeners, link, dialog, title, content, pageLink };
}

test('reference link opens the dialog and retains the detail page link', () => {
	const { listeners, link, dialog, title, content, pageLink } = setup();
	let prevented = false;
	listeners.click({ button: 0, preventDefault() { prevented = true; } });
	assert.equal(prevented, true);
	assert.equal(dialog.open, true);
	assert.equal(title.textContent, 'Pilot');
	assert.equal(content.value, 'Projektinhalt');
	assert.equal(pageLink.href, link.href);
	listeners.close();
	assert.equal(dialog.open, false);
});

test('modified clicks and browsers without dialog support keep the normal link', () => {
	const { listeners } = setup();
	let prevented = false;
	listeners.click({ button: 0, ctrlKey: true, preventDefault() { prevented = true; } });
	assert.equal(prevented, false);
	assert.equal(setup(false).listeners.click, undefined);
});
