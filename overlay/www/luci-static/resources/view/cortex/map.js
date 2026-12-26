'use strict';
'require view';
'require dom';
'require rpc';
'require cortex.world as W';

/*
 * Where Your Data Goes (ported from LOOKOUT-JIDU /map):
 * Interactive 3D dotted globe, arcs from home, country breakdown,
 * carrier 100-dot waffle chart, server operators, and placement table.
 * Backed by easywrt.map (reads LOOKOUT-JIDU ins.json when present,
 * with graceful conntrack fallback).
 */

const callMapData = rpc.declare({
	object: 'easywrt.map',
	method: 'data',
	expect: { '': {} }
});

const callIsp = rpc.declare({
	object: 'cortex.isp',
	method: 'status',
	expect: { '': {} }
});

const HOME = 'IN', HOMENAME = 'India';
const WN = { now: 0, today: 1, week: 7, month: 30 };
const WL = { now: _('Right now'), today: _('Today'), week: _('Last 7 days'), month: _('Last 30 days') };
const HOWK = {
	lat: _('response time'),
	hdr: _('server says'),
	rdns: _('host name says'),
	regl: _('registration, timing agrees'),
	reg: _('registration only'),
	wait: _('measuring…'),
	none: _("doesn't answer")
};
const rad = Math.PI / 180;

let regionNames = null;
try { regionNames = new Intl.DisplayNames(['en'], { type: 'region' }); } catch (e) {}
const cname = (cc) => cc === '--' ? _('Unknown') : (regionNames && regionNames.of(cc)) || cc;
const flag = (cc) => /^[A-Z]{2}$/.test(cc) ? String.fromCodePoint(...[...cc].map((c) => 0x1F1E6 + c.charCodeAt(0) - 65)) : '🌐';
const pct = (v, t) => t ? (v / t) * 100 : 0;
const pf = (p) => p >= 10 ? Math.round(p) + '%' : p >= 1 ? p.toFixed(1).replace(/\.0$/, '') + '%' : p > 0 ? '<1%' : '0%';
const obj = (o) => o && typeof o === 'object' && !Array.isArray(o) ? o : {};
const sum = (o) => Object.values(obj(o)).reduce((a, b) => a + (+b || 0), 0);
const add = (a, b) => { Object.entries(obj(b)).forEach(([k, v]) => { a[k] = (a[k] || 0) + (+v || 0); }); return a; };
const dkey = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

const LAND = [];
(W.rows || []).forEach((r, ri) => {
	const lat = W.lat0 - ri * W.step;
	const bits = [...r].map((h) => parseInt(h, 16).toString(2).padStart(4, '0')).join('');
	const dl = W.step / Math.max(0.2, Math.cos(lat * rad));
	for (let lon = -180 + dl / 2; lon < 180; lon += dl) {
		const i = Math.floor((lon + 180) / W.step);
		if (bits[i] === '1') LAND.push([lon * rad, Math.sin(lat * rad), Math.cos(lat * rad)]);
	}
});
const cen = (cc) => (W.c && W.c[cc]) || null;

function slerp(a, b, t) {
	const v = (q) => [Math.cos(q[1] * rad) * Math.cos(q[0] * rad), Math.cos(q[1] * rad) * Math.sin(q[0] * rad), Math.sin(q[1] * rad)];
	const A = v(a), B = v(b);
	const d = Math.acos(Math.min(1, A[0] * B[0] + A[1] * B[1] + A[2] * B[2]));
	const s = Math.sin(d) || 1;
	const k1 = Math.sin((1 - t) * d) / s, k2 = Math.sin(t * d) / s;
	const P = [k1 * A[0] + k2 * B[0], k1 * A[1] + k2 * B[1], k1 * A[2] + k2 * B[2]];
	return [Math.atan2(P[1], P[0]) / rad, Math.asin(Math.max(-1, Math.min(1, P[2]))) / rad, d];
}

return view.extend({
	handleSaveApply: null,
	handleSave: null,
	handleReset: null,

	load() {
		return Promise.all([
			L.resolveDefault(callMapData(), null),
			L.resolveDefault(callIsp(), null)
		]);
	},

	render([initial, isp]) {
		this.data = initial;
		this.ispOrg = (isp && (isp.isp || isp.org)) || 'ISP';
		this.when = 'today';
		this.dev = null;
		this.G = { lam: 78, phi: 18 };
		this.pins = [];
		this.arcs = [];
		this.pinEls = [];
		this.raf = 0;

		const root = E('div', { 'class': 'ew-map' });
		this.root = root;

		this.whenSel = E('select', {
			'class': 'ew-map-sel',
			'aria-label': _('Period'),
			'change': () => { this.when = this.whenSel.value; this.paint(); }
		}, Object.entries(WL).map(([k, lbl]) => E('option', { value: k, selected: k === this.when ? 'selected' : null }, [lbl])));

		this.devSel = E('select', {
			'class': 'ew-map-sel',
			'aria-label': _('Device'),
			'change': () => { this.dev = this.devSel.value || null; this.paint(); }
		}, [E('option', { value: '' }, [_('All devices')])]);

		this.pqEl = E('span', { 'class': 'ew-map-pq' });
		this.bodyEl = E('div', { 'class': 'ew-map-grid' });

		root.appendChild(E('div', { 'class': 'ew-map-head' }, [
			E('div', { 'class': 'ew-map-controls' }, [this.whenSel, this.devSel]),
			this.pqEl
		]));
		root.appendChild(this.bodyEl);

		this.refreshDevices();
		this.paint();
		this.timer = setInterval(() => this.poll(), 15000);
		this._onResize = () => this.fit();
		window.addEventListener('resize', this._onResize);

		return root;
	},

	poll() {
		if (!this.root.isConnected) {
			clearInterval(this.timer);
			window.removeEventListener('resize', this._onResize);
			return;
		}
		L.resolveDefault(callMapData(), null).then((d) => {
			if (!d) return;
			this.data = d;
			this.refreshDevices();
			this.paint();
		});
	},

	refreshDevices() {
		const tot = {};
		const days = obj(this.data && this.data.days);
		Object.values(days).forEach((d) => {
			Object.entries(obj(obj(obj(d).geo).dg)).forEach(([m, v]) => {
				tot[m] = (tot[m] || 0) + sum(obj(v).c);
			});
		});
		const macs = Object.keys(tot).filter((m) => tot[m] > 0).sort((a, b) => tot[b] - tot[a]).slice(0, 16);
		dom.content(this.devSel, [
			E('option', { value: '', selected: !this.dev ? 'selected' : null }, [_('All devices')])
		].concat(macs.map((m) => E('option', { value: m, selected: this.dev === m ? 'selected' : null }, [m]))));
	},

	pick() {
		const X = this.data || {};
		const days = obj(X.days);
		const c = {}, o = {}, ca = {}, sr = {};
		let ai = 0, label = '';
		const take = (g) => {
			g = obj(g);
			if (g.v !== 2 && this.when !== 'now') return;
			if (this.dev) {
				const d = obj(obj(g.dg)[this.dev]);
				add(c, d.c); add(o, d.o); ai += +d.ai || 0;
			} else {
				add(c, g.c); add(o, g.o); ai += +g.ai || 0; add(sr, g.sr);
			}
			Object.entries(obj(g.ca)).forEach(([cc, a]) => { ca[cc] = add(ca[cc] || {}, a); });
		};
		if (this.when === 'now') {
			take(X.now);
			label = _('right now');
		} else {
			const n = WN[this.when] || 1, now = new Date();
			for (let i = 0; i < n; i++) {
				const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i);
				const x = days[dkey(d)];
				if (x) take(x.geo);
			}
			label = n === 1 ? _('today') : _('in the last %d days').format(n);
		}
		return { c, o, ca, sr, ai, label, tot: sum(c) };
	},

	paintPq() {
		const q = this.data && this.data.pq;
		const live = q && (Date.now() / 1000 - q.t < 25) ? q : null;
		if (!this.data || this.data.source === 'conntrack') {
			dom.content(this.pqEl, [E('span', { 'class': 'ew-map-dot idle' }), _('Live conntrack view')]);
			return;
		}
		const n = live ? (live.todo + live.done) : 0;
		const working = !live || live.todo > 0;
		dom.content(this.pqEl, working
			? [E('span', { 'class': 'ew-map-dot busy' }), live && n ? _('Checking locations · %d of %d').format(live.done, n) : _('Starting location check…')]
			: [E('span', { 'class': 'ew-map-dot ok' }), _('Locations up to date')]);
	},

	paint() {
		this.paintPq();
		const P = this.pick(), T = P.tot;
		const real = (cc) => /^[A-Z]{2}$/.test(cc);
		const ctry = Object.entries(P.c).filter(([cc, v]) => v > 0 && real(cc)).sort((a, b) => b[1] - a[1]);
		const home = P.c[HOME] || 0;
		const abroad = ctry.filter(([cc]) => cc !== HOME);
		const un = (k) => P.c[k] || 0;
		const unA = un('?A'), unN = un('?N') + un('?U') + un('--'), unM = un('?M'), unT = unA + unN + unM;

		const homeLL = cen(HOME) || [79.6, 22.9];
		this.pins = [{ ll: homeLL, lab: `${flag(HOME)} Home ${pf(pct(home, T))}`, home: true }];
		this.arcs = [];
		abroad.forEach(([cc, v], i) => {
			const ll = cen(cc);
			if (!ll) return;
			const p = pct(v, T);
			this.arcs.push([ll, p]);
			this.pins.push({ ll, lab: i < 4 && p >= 1 ? `${flag(cc)} ${cname(cc)} ${pf(p)}` : '', cc });
		});

		const air = Math.min(P.ai || 0, home);
		const rest = Math.max(0, home - air);
		const out = abroad.reduce((a, [, v]) => a + v, 0) + unA;
		const W3 = [
			[_('Inside %s').format(this.ispOrg), air, 'var(--u-blue)'],
			[_('Rest of %s').format(HOMENAME), rest, 'var(--u-green)'],
			[_('Abroad'), out, 'var(--u-amber)']
		];
		if (unN + unM > 0) W3.push([_("Couldn't place"), unN + unM, 'var(--u-t3)']);
		const pcs = W3.map((w) => Math.round(pct(w[1], T)));
		if (T > 0) {
			const fix = 100 - pcs.reduce((a, b) => a + b, 0);
			pcs[pcs.indexOf(Math.max(...pcs))] += fix;
		}

		const own = Object.entries(P.o).filter(([k, v]) => v > 0 && k !== '~').sort((a, b) => b[1] - a[1]).slice(0, 8);
		const elseVal = (P.o['~'] || 0) + Object.entries(P.o).filter(([k]) => k !== '~' && !own.find((x) => x[0] === k)).reduce((a, [, v]) => a + v, 0);
		const oMax = Math.max(own.length ? own[0][1] : 0, elseVal, 1);
		const cMax = ctry.length ? ctry[0][1] : 1;

		const heroCard = E('div', { 'class': 'ew-map-card' }, T ? [
			E('div', { 'class': 'ew-map-hero' }, [pf(pct(home, T))]),
			E('div', { 'class': 'ew-map-sub' }, [_('of data stays in %s').format(HOMENAME)]),
			E('div', { 'class': 'ew-map-facts' }, [
				E('div', {}, [E('span', {}, [_('Countries reached')]), E('b', {}, [String(ctry.length)])]),
				E('div', {}, [E('span', {}, [_('Period')]), E('b', {}, [WL[this.when]])])
			])
		] : [
			E('div', { 'class': 'ew-map-hero' }, ['—']),
			E('div', { 'class': 'ew-map-sub' }, [
				this.data && this.data.source === 'conntrack'
					? _('LOOKOUT-JIDU GeoIP archive not found yet — showing live conntrack endpoints below.')
					: _('No traffic measured %s.').format(P.label)
			])
		]);

		const carrierCard = E('div', { 'class': 'ew-map-card' }, [
			E('div', { 'class': 'ew-map-ct' }, [E('h3', {}, [_('Who carries it')]), E('span', {}, [_('share of data')])]),
			E('div', { 'class': 'ew-map-waf' }, W3.map((w, i) => E('div', { 'class': 'ew-map-wrow' }, [
				E('div', { 'class': 'ew-map-wp' }, [
					E('b', {}, [`${pcs[i]}%`]),
					E('span', {}, [w[0]])
				]),
				E('div', { 'class': 'ew-map-dots' }, Array.from({ length: 100 }, (_, j) =>
					E('i', { style: j < pcs[i] ? `background:${w[2]}` : null })))
			])))
		]);

		const ownerCard = E('div', { 'class': 'ew-map-card' }, [
			E('div', { 'class': 'ew-map-ct' }, [E('h3', {}, [_('Who runs the servers')]), E('span', {}, [_('share of data')])]),
			E('div', { 'class': 'ew-map-bars' }, own.map(([k, v]) => E('div', { 'class': 'ew-map-brow' }, [
				E('span', { 'class': 'ew-map-bn' }, [k]),
				E('div', { 'class': 'ew-map-bt' }, [E('b', { style: `width:${(v / oMax) * 100}%` })]),
				E('span', { 'class': 'ew-map-bv' }, [pf(pct(v, T))])
			])).concat(elseVal > 0 ? [E('div', { 'class': 'ew-map-brow' }, [
				E('span', { 'class': 'ew-map-bn' }, [_('Everyone else')]),
				E('div', { 'class': 'ew-map-bt' }, [E('b', { style: `width:${(elseVal / oMax) * 100}%;background:var(--u-t3)` })]),
				E('span', { 'class': 'ew-map-bv' }, [pf(pct(elseVal, T))])
			])] : [E('div', { 'class': 'ew-map-sub' }, [_('No operator breakdown yet.')])]))
		]);

		this.cv = E('canvas', { 'class': 'ew-map-cv', 'role': 'img', 'aria-label': _('Interactive globe showing where router traffic goes.') });
		this.behindEl = E('div', { 'class': 'ew-map-behind' });
		this.pinLayer = E('div', { 'class': 'ew-map-pins' }, this.pins.map((p) =>
			E('div', { 'class': `ew-map-pin${p.home ? ' home' : ''}` }, [
				E('span', { 'class': 'ew-map-pdot' }),
				p.lab ? E('span', { 'class': 'ew-map-plab' }, [p.lab]) : ''
			])));
		this.globeStage = E('div', { 'class': 'ew-map-stage' }, [ this.cv, this.pinLayer ]);
		this.globeBox = E('div', { 'class': 'ew-map-card ew-map-globe' }, [
			E('div', { 'class': 'ew-map-ct' }, [E('h3', {}, [_('Where it goes')]), E('span', {}, [_('arcs from home, thicker for more data')])]),
			this.behindEl,
			this.globeStage,
			E('div', { 'class': 'ew-map-gfoot' }, [
				E('span', {}, [_('↔ Drag to turn')]),
				E('span', {}, [_('Natural Earth · DB-IP · iptoasn')])
			])
		]);

		const countryCard = E('div', { 'class': 'ew-map-card' }, [
			E('div', { 'class': 'ew-map-ct' }, [E('h3', {}, [_('Countries')]), E('span', {}, [_('tap one to turn the globe')])]),
			E('div', { 'class': 'ew-map-bars tap' }, ctry.slice(0, unT ? 9 : 10).map(([cc, v]) => E('div', {
				'class': 'ew-map-brow',
				'click': () => { const ll = cen(cc); if (ll) this.turnTo(ll); }
			}, [
				E('span', { 'class': 'ew-map-bn' }, [`${flag(cc)} ${cname(cc)}`]),
				E('div', { 'class': 'ew-map-bt' }, [E('b', { style: `width:${(v / cMax) * 100}%` })]),
				E('span', { 'class': 'ew-map-bv' }, [pf(pct(v, T))])
			])).concat(unT ? [E('div', { 'class': 'ew-map-brow' }, [
				E('span', { 'class': 'ew-map-bn' }, [`🌐 ${_("Couldn't place")}`]),
				E('div', { 'class': 'ew-map-bt' }, [E('b', { style: `width:${(unT / cMax) * 100}%;background:var(--u-t3)` })]),
				E('span', { 'class': 'ew-map-bv' }, [pf(pct(unT, T))])
			])] : (!ctry.length ? [E('div', { 'class': 'ew-map-sub' }, [_('No countries placed yet.')])] : [])))
		]);

		const top = Array.isArray(obj(this.data && this.data.now).top) ? this.data.now.top.filter((x) => x && x.d) : [];
		const placementsCard = E('div', { 'class': 'ew-map-card ew-map-wide' }, [
			E('div', { 'class': 'ew-map-ct' }, [E('h3', {}, [_('Check the placements')]), E('span', {}, [_('busiest servers right now, and how each was placed')])]),
			top.length ? E('div', { 'class': 'ew-map-tbl' }, top.slice(0, 20).map((x) => E('div', { 'class': 'ew-map-tr' }, [
				E('span', { 'class': 'ew-map-dm' }, [x.d]),
				E('span', { 'class': 'ew-map-wh' }, [/^[A-Z]{2}$/.test(x.cc) ? `${flag(x.cc)} ${cname(x.cc)}` : `🌐 ${x.cc === '?M' ? _('Measuring…') : _("Couldn't place")}`]),
				E('span', { 'class': 'ew-map-ms' }, [x.ms != null ? `${x.ms < 10 ? (+x.ms).toFixed(1).replace(/\.0$/, '') : Math.round(x.ms)} ms` : '—']),
				E('span', { 'class': 'ew-map-hw' }, [HOWK[x.h] || x.h || ''])
			]))) : E('div', { 'class': 'ew-map-sub' }, [_('No active connections reported yet.')])
		]);

		dom.content(this.bodyEl, [
			E('div', { 'class': 'ew-map-col' }, [heroCard, carrierCard, ownerCard]),
			this.globeBox,
			countryCard,
			placementsCard
		]);

		this.pinEls = [...this.pinLayer.children];
		this.bindGlobe();
		requestAnimationFrame(() => this.fit());
	},

	fit() {
		if (!this.globeStage || !this.cv) return;
		const rect = this.globeStage.getBoundingClientRect();
		this.dpr = Math.max(window.devicePixelRatio || 1, 2);
		this.Wd = Math.max(240, Math.round(rect.width || this.globeStage.clientWidth || 360));
		this.Ht = Math.max(360, Math.round(rect.height || this.globeStage.clientHeight || 440));
		this.cv.width = Math.round(this.Wd * this.dpr);
		this.cv.height = Math.round(this.Ht * this.dpr);
		this.cv.style.width = `${this.Wd}px`;
		this.cv.style.height = `${this.Ht}px`;
		this.R = Math.max(75, Math.min(this.Wd / 2 - 36, this.Ht / 2 - 24));
		this.cx = this.Wd / 2;
		this.cy = this.Ht / 2;
		this.drawGlobe();
	},

	proj(lon, lat, h = 1) {
		const l = lon * rad - this.G.lam * rad, p = lat * rad, f0 = this.G.phi * rad;
		const cp = Math.cos(p), sp = Math.sin(p);
		const X = cp * Math.sin(l);
		const Y = Math.cos(f0) * sp - Math.sin(f0) * cp * Math.cos(l);
		const Z = Math.sin(f0) * sp + Math.cos(f0) * cp * Math.cos(l);
		return [this.cx + this.R * h * X, this.cy - this.R * h * Y, Z];
	},

	drawGlobe() {
		if (!this.cv || !this.R) return;
		const c = this.cv.getContext('2d');
		const dark = document.documentElement.getAttribute('data-darkmode') === 'true';
		const sea1 = dark ? '#202631' : '#f4f7fb';
		const sea2 = dark ? '#161b23' : '#e6ecf4';
		const land = dark ? '#5b6678' : '#b7c2d0';
		const ring = dark ? 'rgba(255,255,255,0.12)' : 'rgba(15,23,42,0.1)';
		const pinC = dark ? '#59a6ff' : '#006fff';

		c.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
		c.clearRect(0, 0, this.Wd, this.Ht);

		const g = c.createRadialGradient(this.cx - this.R * 0.35, this.cy - this.R * 0.4, this.R * 0.1, this.cx, this.cy, this.R);
		g.addColorStop(0, sea1);
		g.addColorStop(1, sea2);
		c.beginPath();
		c.arc(this.cx, this.cy, this.R, 0, Math.PI * 2);
		c.fillStyle = g;
		c.fill();
		c.strokeStyle = ring;
		c.lineWidth = 1;
		c.stroke();

		c.fillStyle = land;
		const l0 = this.G.lam * rad, f0 = this.G.phi * rad, sf = Math.sin(f0), cf = Math.cos(f0);
		const ds = this.R * (W.step || 1.5) * rad * 0.3;
		for (const [lon, sp, cp] of LAND) {
			const l = lon - l0, cl = Math.cos(l), Z = sf * sp + cf * cp * cl;
			if (Z <= 0) continue;
			const X = cp * Math.sin(l), Y = cf * sp - sf * cp * cl;
			c.globalAlpha = 0.25 + 0.75 * Z;
			c.beginPath();
			c.arc(this.cx + this.R * X, this.cy - this.R * Y, ds * (0.55 + 0.45 * Z), 0, Math.PI * 2);
			c.fill();
		}

		c.globalAlpha = 1;
		c.strokeStyle = pinC;
		c.lineCap = 'round';
		const home = cen(HOME) || [79.6, 22.9];
		if (this.proj(home[0], home[1])[2] > 0.08) {
			this.arcs.forEach(([to, p]) => {
				if (this.proj(to[0], to[1])[2] <= 0.08) return;
				c.lineWidth = 1.2 + Math.min(4, p / 10);
				c.globalAlpha = 0.35 + Math.min(0.6, p / 25);
				c.beginPath();
				let pen = false;
				for (let i = 0; i <= 56; i++) {
					const t = i / 56, [lo, la, d] = slerp(home, to, t);
					const h = 1 + Math.sin(Math.PI * t) * Math.min(0.1, d * 0.08);
					const [x, y] = this.proj(lo, la, h);
					if (this.proj(lo, la)[2] > 0.02) { pen ? c.lineTo(x, y) : c.moveTo(x, y); pen = true; } else pen = false;
				}
				c.stroke();
			});
		}

		c.globalAlpha = 1;
		const hidden = [];
		this.pins.forEach((p, i) => {
			const [x, y, Z] = this.proj(p.ll[0], p.ll[1]);
			const el = this.pinEls[i];
			if (!el) return;
			const vis = Z > 0.08;
			el.style.display = vis ? '' : 'none';
			if (vis) {
				el.style.transform = `translate(${x}px, ${y}px)`;
			} else if (p.lab && !p.home) {
				hidden.push(E('button', {
					'type': 'button',
					'class': 'ew-map-pill',
					'click': () => this.turnTo(p.ll)
				}, [p.lab]));
			}
		});
		dom.content(this.behindEl, hidden.length ? [E('span', {}, [_('Behind the globe')])].concat(hidden) : []);
	},

	turnTo(ll) {
		const l0 = this.G.lam, p0 = this.G.phi;
		const dl = ((ll[0] - l0 + 540) % 360) - 180;
		const dp = Math.max(-35, Math.min(45, ll[1] * 0.7)) - p0;
		const t0 = performance.now();
		const step = (t) => {
			const k = Math.min(1, (t - t0) / 700), e = 1 - Math.pow(1 - k, 3);
			this.G.lam = l0 + dl * e;
			this.G.phi = p0 + dp * e;
			this.drawGlobe();
			if (k < 1) requestAnimationFrame(step);
		};
		requestAnimationFrame(step);
	},

	bindGlobe() {
		const cv = this.cv;
		if (!cv) return;
		let drag = null;
		cv.addEventListener('pointerdown', (e) => { drag = [e.clientX, e.clientY, this.G.lam, this.G.phi]; cv.setPointerCapture(e.pointerId); });
		cv.addEventListener('pointermove', (e) => {
			if (!drag || !this.R) return;
			const k = 180 / (Math.PI * this.R);
			this.G.lam = drag[2] - (e.clientX - drag[0]) * k;
			this.G.phi = Math.max(-60, Math.min(70, drag[3] + (e.clientY - drag[1]) * k));
			cancelAnimationFrame(this.raf);
			this.raf = requestAnimationFrame(() => this.drawGlobe());
		});
		const end = () => { drag = null; };
		cv.addEventListener('pointerup', end);
		cv.addEventListener('pointercancel', end);
	}
});
