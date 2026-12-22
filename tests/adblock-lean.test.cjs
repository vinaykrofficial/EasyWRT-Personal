const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const dashwSrc = fs.readFileSync(path.join(root, 'overlay/www/luci-static/resources/cortex/dashw.js'), 'utf8');
const activitySrc = fs.readFileSync(path.join(root, 'overlay/www/luci-static/resources/cortex/activity.js'), 'utf8');

function el(tag, attrs, children = []) {
	const list = (Array.isArray(children) ? children : [children]).filter((c) => c != null && c !== '');
	return { tag, attrs: attrs || {}, children: list };
}

function textOf(node) {
	if (node == null) return '';
	if (typeof node !== 'object') return String(node);
	return node.children.map(textOf).join('');
}

function findAll(node, pred, out = []) {
	if (!node || typeof node !== 'object') return out;
	if (pred(node)) out.push(node);
	for (const c of node.children || []) findAll(c, pred, out);
	return out;
}

function loadDashw(overrides = {}) {
	const api = overrides.api || {};
	const base = {
		baseclass: { extend: (x) => x },
		rpc: { declare: ({ object, method }) => (...args) => api[`${object}.${method}`](...args) },
		E: el,
		L: { url: (x) => x },
		_: (s) => s
	};
	const dnsActivity = new Function(...Object.keys(base), activitySrc)(...Object.values(base));
	const env = {
		...base,
		dom: { content: (node, children) => { node.children = Array.isArray(children) ? children : [children]; } },
		cui: { icon: (name) => el('svg', { 'data-icon': name }), svgEl: el, store: overrides.store || (() => null) },
		data: { BAND: {}, fmtBytes: (n) => `${n} B` },
		chanai: {},
		radio: {},
		recognition: { ranking: () => [] },
		dnsActivity,
		...overrides.env
	};
	return new Function(...Object.keys(env),
		'String.prototype.format ||= function (n) { return this.replace(/%[sd]/, n); };\n' + dashwSrc
	)(...Object.values(env));
}

test('adblock-lean-plus widget is registered in default layout and names', () => {
	const widgets = loadDashw();
	assert.equal(widgets.names().adblocklean, 'adblock-lean-plus');
	assert.ok(widgets.layout().includes('adblocklean'));
});

test('adblockLeanCard handles loading, unavailable, not installed, stopped, and paused states', () => {
	const widgets = loadDashw();
	assert.match(textOf(widgets.adblockLeanCard({})), /Loading statistics/);
	assert.match(textOf(widgets.adblockLeanCard({ status: null, stats: null })), /unavailable/);
	assert.match(textOf(widgets.adblockLeanCard({ status: { installed: false }, stats: null })), /not installed/);
	assert.match(textOf(widgets.adblockLeanCard({ status: { installed: true, state: 'paused' }, stats: { mode: 'off' } })), /Paused/);
	assert.match(textOf(widgets.adblockLeanCard({ status: { installed: true, state: 'active' }, stats: { stopped: 'memory limit' } })), /Stopped: memory limit/);
	assert.match(textOf(widgets.adblockLeanCard({ status: { installed: true, state: 'busy:start' }, stats: null })), /Busy: start/);
});

test('adblockLeanCard renders 24-hour stats using guardTotals sparklines', () => {
	const widgets = loadDashw();
	const now = 1700000000;
	const h0 = Math.floor(now / 3600) * 3600;
	const card = widgets.adblockLeanCard({
		status: { installed: true, state: 'active', entries: 251436 },
		stats: {
			available: true,
			mode: 'counts',
			now,
			since: now - 90000,
			local_us: 120,
			hours: [ [ h0 - 3600, 100, 25, 40 ], [ h0, 100, 25, 50 ] ]
		}
	});
	assert.deepEqual(findAll(card, (n) => n.tag === 'strong').map(textOf), ['200', '50']);
	assert.equal(findAll(card, (n) => n.tag === 'span' && n.attrs.class === 'ew-spark' || (n.tag === 'div' && n.attrs.class === 'ew-spark')).length, 2);
	assert.match(textOf(card), /25%/);
	assert.ok(textOf(card).includes(`${(251436).toLocaleString()} entries`));
	assert.match(textOf(card), /120 µs/);
	assert.equal(findAll(card, (n) => n.tag === 'a')[0].attrs.href, 'admin/services/adblock-lean/stats');
});

test('adblockLeanCard falls back to blockset stats when query stats are off', () => {
	const widgets = loadDashw();
	const card = widgets.adblockLeanCard({
		status: { installed: true, state: 'active', entries: 12345, lists: [{ name: 'a' }, { name: 'b' }], resources: { blockset_size: 2048 } },
		stats: { available: true, mode: 'off' }
	});
	assert.deepEqual(findAll(card, (n) => n.tag === 'dd').map(textOf), ['12,345', `${2048 * 1024} B`, '2']);
	assert.match(textOf(card), /Statistics are off/);
	assert.equal(findAll(card, (n) => n.tag === 'a')[0].attrs.href, 'admin/services/adblock-lean/stats');
});

test('dashboard shares luci.adblock-lean reads across redraws', async () => {
	let statusReads = 0, statsReads = 0;
	const widgets = loadDashw({
		store: () => ['adblocklean'],
		api: {
			'luci.adblock-lean.status': async () => { statusReads++; return { installed: true, state: 'active', entries: 42 }; },
			'luci.adblock-lean.get_stats': async () => { statsReads++; return { available: true, mode: 'off' }; }
		}
	});
	const v = { snap: { clients: [], radios: [] }, widgets: el('div') };
	widgets.draw(v);
	widgets.draw(v);
	await new Promise((r) => setImmediate(r));
	assert.equal(statusReads, 1);
	assert.equal(statsReads, 1);
	assert.deepEqual(findAll(v.widgets, (n) => n.tag === 'dd').map(textOf), ['42']);
});

test('easywrt-protection ACL grants read-only access to luci.adblock-lean', () => {
	const acl = JSON.parse(fs.readFileSync(path.join(root, 'overlay/usr/share/rpcd/acl.d/easywrt-protection.json'), 'utf8'));
	assert.deepEqual(acl['easywrt-protection'].read.ubus['luci.adblock-lean'], ['status', 'get_stats']);
});
