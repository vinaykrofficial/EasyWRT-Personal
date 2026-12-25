'use strict';
'require view';
'require dom';
'require rpc';
'require fs';
'require uci';
'require cortex.data as data';
'require cortex.ui as cui';

/*
 * Traffic & SQM (Flux integration): Live Monitor, Speed & Uptime, Usage History,
 * and SQM. Backed by flux.monitor, 99-flux-wan, vnstat, nlbwmon, and sqm-scripts.
 */

const SAMPLES = 60;
const DNS_ONLY = new Set(['1.1.1.1', '1.0.0.1', '8.8.8.8', '8.8.4.4', '9.9.9.9']);
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const TABS = [
	{ id: 'live', label: _('Live Monitor') },
	{ id: 'speed', label: _('Speed & Uptime') },
	{ id: 'usage', label: _('Usage History') },
	{ id: 'sqm', label: _('SQM') }
];

const callDevStatus = rpc.declare({ object: 'network.device', method: 'status', expect: { '': {} } });
const callIfaceDump = rpc.declare({ object: 'network.interface', method: 'dump', expect: { '': {} } });
const callRcList = rpc.declare({ object: 'rc', method: 'list', expect: { '': {} } });
const callRcInit = rpc.declare({ object: 'rc', method: 'init', params: ['name', 'action'], expect: { '': {} } });

const callMonCaps = rpc.declare({ object: 'flux.monitor', method: 'capabilities', expect: { '': {} } });
const callMonStatus = rpc.declare({ object: 'flux.monitor', method: 'status', expect: { '': {} } });
const callMonJob = rpc.declare({ object: 'flux.monitor', method: 'speed_job', expect: { '': {} } });
const callMonProbe = rpc.declare({ object: 'flux.monitor', method: 'probe_now', expect: { '': {} } });
const callMonSpeed = rpc.declare({ object: 'flux.monitor', method: 'run_speedtest', params: ['backend', 'server'], expect: { '': {} } });
const callMonClear = rpc.declare({ object: 'flux.monitor', method: 'clear_history', params: ['target'], expect: { '': {} } });

const fmtMbps = (m) => {
	if (!Number.isFinite(m) || m <= 0) return { val: '0.0', unit: 'Mbps' };
	if (m >= 1000) return { val: (m / 1000).toFixed(2), unit: 'Gbps' };
	if (m < 1) return { val: String(Math.round(m * 1000)), unit: 'Kbps' };
	return { val: m.toFixed(1), unit: 'Mbps' };
};
const fmtTs = (sec) => sec ? new Date(sec * 1000).toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : '—';
const fmtDay = (sec) => sec ? new Date(sec * 1000).toLocaleDateString(undefined, { month: 'numeric', day: 'numeric' }) : '';
const fmtDur = (sec) => sec > 0 ? data.fmtDuration(sec) : '—';
const num = (v) => { const n = Number(v); return Number.isFinite(n) ? n : 0; };
const csvCell = (v) => {
	const s = String(v ?? '');
	return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
};
function downloadCsv(name, rows) {
	const blob = new Blob([rows.map((r) => r.map(csvCell).join(',')).join('\n')], { type: 'text/csv' });
	const url = URL.createObjectURL(blob);
	const a = E('a', { href: url, download: name });
	document.body.appendChild(a);
	a.click();
	a.remove();
	window.setTimeout(() => URL.revokeObjectURL(url), 5000);
}
function card(title, sub, body, cls = '') {
	return E('section', { class: `u-box fx-card ${cls}` }, [
		title ? E('div', { class: 'fx-card-h' }, [E('span', {}, [title]), sub || '']) : ''
	].concat(body));
}
function statCard(label, value, unit, sub, cls = '') {
	return E('section', { class: `u-box fx-card ${cls}` }, [
		E('div', { class: 'fx-stat-k' }, [label]),
		E('div', { class: 'fx-stat-v' }, [value, unit ? E('small', {}, [unit]) : '']),
		sub ? E('div', { class: 'fx-stat-s' }, [sub]) : ''
	]);
}
function computeAvailability(events, probeDown, probeDownSince) {
	const now = Math.floor(Date.now() / 1000);
	const list = (events || []).slice().sort((a, b) => num(a.ts) - num(b.ts));
	let outages = 0, downSec = 0, firstTs = 0;
	for (const ev of list) {
		if (!firstTs && ev.ts > 0) firstTs = ev.ts;
		if (ev.action === 'down') outages++;
		if (ev.action === 'up' && ev.durationSec > 0) downSec += num(ev.durationSec);
	}
	if (probeDown && probeDownSince > 0 && now > probeDownSince) downSec += now - probeDownSince;
	const span = firstTs > 0 ? Math.max(60, now - firstTs) : 0;
	const pct = span > 0 ? Math.max(0, Math.min(100, (1 - downSec / span) * 100)) : (probeDown ? 0 : 100);
	return { pct, outages, downSec, online: !probeDown };
}
function weeklyUsage(dayEntries) {
	const weeks = new Map();
	for (const d of dayEntries || []) {
		const dt = d?.date;
		if (!dt?.year || !dt?.month || !dt?.day) continue;
		const day = new Date(Date.UTC(dt.year, dt.month - 1, dt.day));
		const monday = new Date(day.getTime() - ((day.getUTCDay() + 6) % 7) * 86400000);
		const key = monday.getTime();
		const w = weeks.get(key) || { label: `${MONTHS[monday.getUTCMonth()]} ${monday.getUTCDate()}`, rx: 0, tx: 0 };
		w.rx += num(d.rx);
		w.tx += num(d.tx);
		weeks.set(key, w);
	}
	return [...weeks.entries()].sort((a, b) => a[0] - b[0]).map(([, w]) => w);
}
function fileExists(path) {
	return fs.stat(path).then((s) => !!s).catch(() => false);
}

return view.extend({
	load() {
		return Promise.all([data.useStyles(), data.loadCss('flux'), data.load(true).catch(() => null)]);
	},

	render([, , snap]) {
		this.snap = snap;
		this.wanDev = snap?.uplink?.iface?.l3_device || snap?.uplink?.iface?.device || snap?.uplink?.device || '';
		this.tab = TABS.some((t) => `#${t.id}` === location.hash) ? location.hash.slice(1) : 'live';
		this.livePrev = new Map();
		this.liveHist = new Map();
		this.livePrevAt = 0;
		this.liveDispDown = Array(SAMPLES).fill(0);
		this.liveDispUp = Array(SAMPLES).fill(0);
		this.liveHoverIdx = null;
		this.liveDrawnInit = false;
		this.liveTweenRaf = 0;
		this.liveIface = this.wanDev;
		this.usageSpan = 'days';
		this.usageEditing = false;
		this.pickedIfaces = [];
		this.speedBackend = 'auto';
		this.speedServer = '';

		this.body = E('div', { class: 'fx-page' });
		this.tabBar = E('div', { class: 'fx-tabs' });
		this.root = E('div', { class: 'fx-page' }, [this.tabBar, this.body]);
		this.drawTabs();
		this.openTab(this.tab);
		window.addEventListener('hashchange', () => {
			const h = location.hash.slice(1);
			if (TABS.some((t) => t.id === h) && h !== this.tab) this.openTab(h);
		});
		return this.root;
	},

	stopTimers() {
		if (this.liveTimer) { window.clearTimeout(this.liveTimer); this.liveTimer = null; }
		if (this.jobTimer) { window.clearTimeout(this.jobTimer); this.jobTimer = null; }
		if (this.liveTweenRaf) { window.cancelAnimationFrame(this.liveTweenRaf); this.liveTweenRaf = 0; }
	},

	drawTabs() {
		dom.content(this.tabBar, cui.cap(TABS, this.tab, (id) => {
			location.hash = `#${id}`;
			this.openTab(id);
		}, 'u-cap-sm'));
	},

	openTab(id) {
		this.stopTimers();
		this.tab = id;
		this.drawTabs();
		if (id === 'live') return this.startLive();
		if (id === 'speed') return this.loadSpeed();
		if (id === 'usage') return this.loadUsage();
		if (id === 'sqm') return this.loadSqm();
	},

	/* ── Tab 1: Live Monitor ── */
	startLive() {
		this.liveShown = false;
		dom.content(this.body, E('div', { class: 'fx-head' }, [
			E('div', {}, [E('h2', {}, [_('Live Monitor')]), E('p', {}, [_('Live speed of each network interface, updated every second. Hover the chart for exact readings.')])])
		]));
		this.liveStatsEl = E('div', { class: 'fx-grid' });
		this.liveIfacesEl = E('div', { class: 'fx-ifaces' });
		this.liveCanvas = E('canvas', { width: 800, height: 260, 'aria-label': _('Live throughput chart') });
		this.liveCanvas.addEventListener('mousemove', (ev) => {
			const rect = this.liveCanvas.getBoundingClientRect();
			const padL = 52, padR = 12;
			const rel = (ev.clientX - rect.left - padL) / Math.max(1, rect.width - padL - padR);
			this.liveHoverIdx = Math.max(0, Math.min(SAMPLES - 1, Math.round(rel * (SAMPLES - 1))));
			this.drawLiveChart();
		});
		this.liveCanvas.addEventListener('mouseleave', () => {
			this.liveHoverIdx = null;
			this.drawLiveChart();
		});
		this.liveChartEl = E('div', { class: 'fx-chart-wrap' }, [this.liveCanvas]);
		this.liveTableEl = E('div', { class: 'fx-tbl-wrap' });
		this.body.appendChild(this.liveStatsEl);
		this.body.appendChild(card(_('Throughput'), E('div', { class: 'fx-actions' }, [
			this.liveIfacesEl,
			E('span', { class: 'fx-sub' }, [_('last 60 s · Mbps')]),
			E('span', { class: 'fx-badge ok' }, [_('Auto · 1s')])
		]), [this.liveChartEl]));
		this.body.appendChild(card(_('Interfaces'), E('span', { class: 'fx-sub' }, [_('totals since boot')]), [this.liveTableEl]));
		this.drawLiveChart();
		this.pollLive();
	},

	async pollLive() {
		if (this.tab !== 'live' || (this.liveShown && !this.root.isConnected)) return;
		this.liveShown = this.liveShown || this.root.isConnected;
		if (!document.hidden) {
			const t0 = performance.now();
			const res = await callDevStatus().catch(() => null);
			const now = (t0 + performance.now()) / 2;
			if (res && typeof res === 'object') this.updateLive(res, now);
		}
		this.liveTimer = window.setTimeout(() => this.pollLive(), 1000);
	},

	updateLive(status, nowTs, instant = false) {
		const isSample = nowTs != null;
		const dt = isSample && this.livePrevAt ? (nowTs - this.livePrevAt) / 1000 : 0;
		if (isSample && this.livePrevAt && dt < 0.35) return;
		if (isSample) this.livePrevAt = nowTs;
		const rows = [];
		for (const [name, info] of Object.entries(status)) {
			if (name === 'lo' || !info?.statistics) continue;
			const rx = num(info.statistics.rx_bytes), tx = num(info.statistics.tx_bytes);
			const prev = this.livePrev.get(name);
			let down = 0, up = 0;
			if (isSample && prev && dt > 0 && rx >= prev.rx && tx >= prev.tx) {
				down = ((rx - prev.rx) * 8) / dt / 1e6;
				up = ((tx - prev.tx) * 8) / dt / 1e6;
			}
			if (isSample) this.livePrev.set(name, { rx, tx });
			let h = this.liveHist.get(name);
			if (!h) { h = { down: Array(SAMPLES).fill(0), up: Array(SAMPLES).fill(0), peak: 0 }; this.liveHist.set(name, h); }
			if (isSample && prev) {
				h.down = h.down.slice(1).concat(down);
				h.up = h.up.slice(1).concat(up);
				h.peak = Math.max(h.peak, down);
			}
			rows.push({ name, down: h.down[SAMPLES - 1], up: h.up[SAMPLES - 1], total: rx + tx });
		}
		rows.sort((a, b) => b.total - a.total);
		const top = rows.filter((r) => r.total > 0).slice(0, 10);
		if (!this.liveIface || !this.liveHist.has(this.liveIface))
			this.liveIface = top.find((r) => r.name === this.wanDev)?.name || top[0]?.name || rows[0]?.name || '';
		const active = rows.find((r) => r.name === this.liveIface) || { name: this.liveIface || '—', down: 0, up: 0 };
		const hist = this.liveHist.get(this.liveIface) || { down: Array(SAMPLES).fill(0), up: Array(SAMPLES).fill(0), peak: 0 };
		const d = fmtMbps(active.down), u = fmtMbps(active.up), p = fmtMbps(hist.peak);
		dom.content(this.liveStatsEl, [
			statCard(_('Download'), d.val, d.unit, '', ''),
			statCard(_('Upload'), u.val, u.unit, '', ''),
			statCard(_('Peak download'), p.val, p.unit, '', ''),
			statCard(_('Interface'), active.name, '', '', '')
		]);
		dom.content(this.liveIfacesEl, top.slice(0, 6).map((r) => E('button', {
			type: 'button', class: r.name === this.liveIface ? 'on' : '',
			click: () => { this.liveIface = r.name; this.updateLive(status, null, true); }
		}, [r.name])));
		this.animateLive(hist, instant);
		dom.content(this.liveTableEl, E('table', { class: 'fx-tbl' }, [
			E('thead', {}, [E('tr', {}, [E('th', {}, [_('Interface')]), E('th', {}, [_('↓ Received')]), E('th', {}, [_('↑ Sent')]), E('th', {}, [_('Total transferred')])])]),
			E('tbody', {}, top.map((r) => {
				const dr = fmtMbps(r.down), ur = fmtMbps(r.up);
				return E('tr', { class: `pick${r.name === this.liveIface ? ' on' : ''}`, click: () => { this.liveIface = r.name; this.updateLive(status, null, true); } }, [
					E('td', {}, [r.name]),
					E('td', { class: 'fx-down' }, [`${dr.val} ${dr.unit}`]),
					E('td', { class: 'fx-up' }, [`${ur.val} ${ur.unit}`]),
					E('td', {}, [data.fmtBytes(r.total)])
				]);
			}))
		]));
	},

	animateLive(h, instant) {
		const hasData = h.down.some((v) => v > 0) || h.up.some((v) => v > 0);
		if (this.liveTweenRaf) { window.cancelAnimationFrame(this.liveTweenRaf); this.liveTweenRaf = 0; }
		const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
		if (instant || !this.liveDrawnInit || !hasData || reduced) {
			this.liveDispDown = h.down.slice();
			this.liveDispUp = h.up.slice();
			this.liveDrawnInit = this.liveDrawnInit || hasData;
			return this.drawLiveChart();
		}
		const startD = this.liveDispDown.slice(1).concat(this.liveDispDown[SAMPLES - 1]);
		const startU = this.liveDispUp.slice(1).concat(this.liveDispUp[SAMPLES - 1]);
		const t0 = performance.now(), DUR = 420;
		const step = (now) => {
			const p = Math.min(1, (now - t0) / DUR);
			const e = 1 - Math.pow(1 - p, 3);
			this.liveDispDown = h.down.map((v, i) => startD[i] + (v - startD[i]) * e);
			this.liveDispUp = h.up.map((v, i) => startU[i] + (v - startU[i]) * e);
			this.drawLiveChart();
			this.liveTweenRaf = p < 1 ? window.requestAnimationFrame(step) : 0;
		};
		this.liveTweenRaf = window.requestAnimationFrame(step);
	},

	drawLiveChart() {
		const canvas = this.liveCanvas;
		if (!canvas) return;
		const rect = canvas.getBoundingClientRect();
		const dpr = Math.min(2, window.devicePixelRatio || 1);
		const W = Math.max(320, Math.round(rect.width || 800));
		const H = 260;
		if (canvas.width !== W * dpr || canvas.height !== H * dpr) {
			canvas.width = W * dpr;
			canvas.height = H * dpr;
		}
		const ctx = canvas.getContext('2d');
		if (!ctx) return;
		ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

		const css = (name, fallback) => getComputedStyle(document.documentElement).getPropertyValue(name).trim() || fallback;
		const line = css('--u-div', 'rgba(128,128,128,.22)');
		const muted = css('--u-t3', '#6b7280');
		const ink = css('--u-t1', '#111827');
		const padL = 52, padR = 12, padT = 12, padB = 22;
		const gw = W - padL - padR, gh = H - padT - padB;
		ctx.clearRect(0, 0, W, H);

		const down = this.liveDispDown, up = this.liveDispUp;
		const rawMax = Math.max(0.5, ...down, ...up);
		const maxV = rawMax < 5 ? Math.max(1, Math.ceil(rawMax)) : Math.ceil(rawMax / 5) * 5;
		ctx.font = '11.5px system-ui, -apple-system, sans-serif';
		ctx.textBaseline = 'middle';

		for (let i = 0; i <= 4; i++) {
			const yy = padT + gh * (i / 4);
			ctx.strokeStyle = line;
			ctx.lineWidth = 1;
			ctx.beginPath();
			ctx.moveTo(padL, yy);
			ctx.lineTo(W - padR, yy);
			ctx.stroke();
			ctx.fillStyle = muted;
			ctx.textAlign = 'right';
			const v = maxV * (1 - i / 4);
			ctx.fillText(v < 10 && v % 1 !== 0 ? v.toFixed(1) : String(Math.round(v)), PAD_L_LABEL(padL), yy);
		}
		function PAD_L_LABEL(p) { return p - 8; }
		ctx.textAlign = 'center';
		ctx.fillStyle = muted;
		ctx.fillText('now', W - padR - 14, H - 8);
		ctx.fillText('-60s', padL + 14, H - 8);

		const X = (i) => padL + gw * (i / (SAMPLES - 1));
		const Y = (v) => Math.max(padT, Math.min(padT + gh, padT + gh * (1 - v / maxV)));
		const traceSmooth = (arr) => {
			ctx.moveTo(X(0), Y(arr[0]));
			for (let i = 1; i < SAMPLES - 1; i++) {
				const xc = (X(i) + X(i + 1)) / 2;
				const yc = (Y(arr[i]) + Y(arr[i + 1])) / 2;
				ctx.quadraticCurveTo(X(i), Y(arr[i]), xc, yc);
			}
			ctx.quadraticCurveTo(X(SAMPLES - 2), Y(arr[SAMPLES - 2]), X(SAMPLES - 1), Y(arr[SAMPLES - 1]));
		};
		const series = (arr, stroke, fillTop, fillBottom) => {
			ctx.beginPath();
			traceSmooth(arr);
			ctx.lineTo(X(SAMPLES - 1), padT + gh);
			ctx.lineTo(X(0), padT + gh);
			ctx.closePath();
			const g = ctx.createLinearGradient(0, padT, 0, padT + gh);
			g.addColorStop(0, fillTop);
			g.addColorStop(1, fillBottom);
			ctx.fillStyle = g;
			ctx.fill();
			ctx.beginPath();
			traceSmooth(arr);
			ctx.strokeStyle = stroke;
			ctx.lineWidth = 2.25;
			ctx.lineCap = 'round';
			ctx.lineJoin = 'round';
			ctx.stroke();
			ctx.beginPath();
			ctx.arc(X(SAMPLES - 1), Y(arr[SAMPLES - 1]), 3.5, 0, Math.PI * 2);
			ctx.fillStyle = stroke;
			ctx.fill();
		};
		series(down, '#16a34a', 'rgba(22,163,74,.44)', 'rgba(22,163,74,.14)');
		series(up, '#2563eb', 'rgba(37,99,235,.42)', 'rgba(37,99,235,.12)');

		const idx = this.liveHoverIdx;
		if (idx != null && idx >= 0 && idx < SAMPLES) {
			const hx = X(idx);
			ctx.strokeStyle = muted;
			ctx.setLineDash([3, 3]);
			ctx.lineWidth = 1;
			ctx.beginPath();
			ctx.moveTo(hx, padT);
			ctx.lineTo(hx, padT + gh);
			ctx.stroke();
			ctx.setLineDash([]);
			const dr = fmtMbps(down[idx]), ur = fmtMbps(up[idx]);
			const label = `-${SAMPLES - 1 - idx}s  ↓ ${dr.val} ${dr.unit}  ↑ ${ur.val} ${ur.unit}`;
			const tw = ctx.measureText(label).width + 16;
			const bx = Math.max(padL, Math.min(W - padR - tw, hx - tw / 2));
			const by = padT + 4;
			ctx.fillStyle = css('--u-card', '#ffffff');
			ctx.strokeStyle = line;
			ctx.lineWidth = 1;
			ctx.fillRect(bx, by, tw, 22);
			ctx.strokeRect(bx, by, tw, 22);
			ctx.fillStyle = ink;
			ctx.textAlign = 'left';
			ctx.fillText(label, bx + 8, by + 11);
		}
	},

	/* ── Tab 2: Speed & Uptime ── */
	async loadSpeed() {
		dom.content(this.body, E('p', { class: 'fx-note' }, [_('Loading speed & uptime…')]));
		const [caps, st] = await Promise.all([callMonCaps().catch(() => null), callMonStatus().catch(() => null)]);
		if (!caps?.available && !st?.available) {
			return dom.content(this.body, card(_('Speed & Uptime'), null, [
				E('p', { class: 'fx-note' }, [_('flux.monitor service is not running. Reload rpcd after installing this package.')])
			]));
		}
		this.monCaps = caps || { tools: {} };
		this.monStatus = st || { events: [], results: [], job: { running: false } };
		if (this.speedBackend === 'auto' && caps?.config?.speedBackend) this.speedBackend = caps.config.speedBackend;
		this.drawSpeed();
		if (this.monStatus.job?.running) this.pollSpeedJob();
	},

	pollSpeedJob() {
		this.jobTimer = window.setTimeout(async () => {
			if (this.tab !== 'speed' || !this.root.isConnected) return;
			const job = await callMonJob().catch(() => null);
			if (!job) return;
			this.monStatus.job = job;
			if (job.running) { this.drawSpeed(); this.pollSpeedJob(); }
			else this.loadSpeed();
		}, 1500);
	},

	drawSpeed() {
		const caps = this.monCaps, st = this.monStatus, tools = caps.tools || {}, job = st.job || {};
		const results = st.results || [], events = st.events || [], latest = results[0];
		const avail = computeAvailability(events, st.probeDown, st.probeDownSince);
		const busy = !!job.running;
		const engineSel = E('select', { class: 'cbi-input-select', 'aria-label': _('Speed test engine'), change: (e) => { this.speedBackend = e.target.value; } }, [
			E('option', { value: 'auto', selected: this.speedBackend === 'auto' ? '' : null }, [_('Auto (Cloudflare HTTPS / netperf)')]),
			tools.http ? E('option', { value: 'http', selected: this.speedBackend === 'http' ? '' : null }, ['Cloudflare HTTPS']) : '',
			tools.netperf ? E('option', { value: 'netperf', selected: this.speedBackend === 'netperf' ? '' : null }, ['speedtest-netperf']) : '',
			tools.iperf3 ? E('option', { value: 'iperf3', selected: this.speedBackend === 'iperf3' ? '' : null }, ['iperf3']) : '',
			tools.cli ? E('option', { value: 'cli', selected: this.speedBackend === 'cli' ? '' : null }, ['speedtest-cli']) : ''
		].filter(Boolean));
		const srvIn = E('input', { type: 'text', class: 'cbi-input-text', value: this.speedServer, placeholder: _('Default server (optional)'), 'aria-label': _('Custom test server'), input: (e) => { this.speedServer = e.target.value; } });
		const msgEl = E('p', { class: job.ok === false ? 'fx-err' : 'fx-note', role: 'status' }, [
			busy ? (job.phase || _('Running speed test…')) : (job.error || '')
		]);

		const runTest = async () => {
			const srv = this.speedServer.trim();
			if (this.speedBackend === 'iperf3' && !srv) { msgEl.className = 'fx-err'; msgEl.textContent = _('Enter an iperf3 server host first.'); return; }
			if ((this.speedBackend === 'iperf3' || this.speedBackend === 'netperf') && DNS_ONLY.has(srv)) {
				msgEl.className = 'fx-err'; msgEl.textContent = _('%s is a DNS IP and does not run %s.').format(srv, this.speedBackend); return;
			}
			const r = await callMonSpeed(this.speedBackend, srv).catch(() => null);
			if (!r?.ok) { msgEl.className = 'fx-err'; msgEl.textContent = r?.error || _('Could not start speed test.'); return; }
			this.monStatus.job = { running: true, phase: _('Starting %s test…').format(r.backend || this.speedBackend), ok: true };
			this.drawSpeed();
			this.pollSpeedJob();
		};
		const probeNow = async () => {
			msgEl.className = 'fx-note'; msgEl.textContent = _('Checking connectivity…');
			const r = await callMonProbe().catch(() => null);
			msgEl.textContent = r ? (r.reachable ? _('Reachable (%s · %s ms)').format(r.target, r.latencyMs ?? '—') : _('Unreachable (%s)').format(r.target)) : _('Check failed.');
			this.loadSpeed();
		};

		const runs = results.slice(0, 14).reverse();
		const peak = Math.max(20, ...runs.map((r) => Math.max(num(r.downMbps), num(r.upMbps))));

		dom.content(this.body, [
			E('div', { class: 'fx-head' }, [
				E('div', {}, [E('h2', {}, [_('Speed & Uptime')]), E('p', {}, [_('Log internet connection drops and measure download, upload, and latency.')])]),
				E('div', { class: 'fx-actions' }, [
					E('button', { type: 'button', class: 'btn', click: probeNow }, [_('Check connectivity')]),
					E('button', { type: 'button', class: 'btn primary', disabled: busy ? '' : null, click: runTest }, [busy ? _('Running…') : _('Run speed test')])
				])
			]),
			E('div', { class: 'fx-grid-2' }, [
				statCard(_('Internet Availability'), `${avail.pct.toFixed(2)}%`, '', `${avail.outages} ${_('outages logged')} · ${_('Downtime')} ${fmtDur(avail.downSec)}`),
				statCard(_('Latest Speed Test'), latest ? num(latest.downMbps).toFixed(1) : '—', latest ? 'Mbps ↓' : '',
					latest ? `↑ ${num(latest.upMbps).toFixed(1)} Mbps · ${latest.loadedPingMs > 0 ? `${latest.loadedPingMs} ms loaded` : `${latest.pingMs || 0} ms`} · ${fmtTs(latest.ts)}` : _('No speed tests yet'))
			]),
			card(_('Speed Test & History'), E('div', { class: 'fx-actions' }, [
				results.length ? E('button', { type: 'button', class: 'btn sm', click: () => downloadCsv('speed-history.csv', [['timestamp', 'download_mbps', 'upload_mbps', 'ping_ms', 'loaded_ping_ms', 'backend', 'server'], ...results.map((r) => [new Date(r.ts * 1000).toISOString(), r.downMbps, r.upMbps, r.pingMs, r.loadedPingMs, r.backend, r.server])]) }, [_('Export CSV')]) : '',
				results.length ? E('button', { type: 'button', class: 'btn sm', click: async () => { if (confirm(_('Clear speed test history?'))) { await callMonClear('speed'); this.loadSpeed(); } } }, [_('Clear')]) : ''
			]), [
				E('div', { class: 'fx-form' }, [
					E('label', { class: 'fx-field' }, [_('Engine'), engineSel]),
					E('label', { class: 'fx-field' }, [_('Test server'), srvIn])
				]),
				msgEl,
				runs.length ? E('div', { class: 'fx-bars' }, runs.map((r) => E('div', { class: 'fx-bar-col', title: `${fmtTs(r.ts)}: ↓ ${num(r.downMbps).toFixed(1)} Mbps · ↑ ${num(r.upMbps).toFixed(1)} Mbps` }, [
					E('div', { class: 'fx-bar-pair' }, [
						E('i', { class: 'dn', style: `height:${Math.max(4, Math.round(num(r.downMbps) / peak * 100))}%` }),
						E('i', { class: 'up', style: `height:${Math.max(4, Math.round(num(r.upMbps) / peak * 100))}%` })
					]),
					E('span', { class: 'fx-bar-lbl' }, [fmtDay(r.ts)])
				]))) : '',
				results.length ? E('div', { class: 'fx-tbl-wrap', style: 'margin-top:8px' }, [E('table', { class: 'fx-tbl' }, [
					E('thead', {}, [E('tr', {}, [E('th', {}, [_('Date')]), E('th', {}, [_('Download')]), E('th', {}, [_('Upload')]), E('th', {}, [_('Latency')]), E('th', {}, [_('Tool / Server')])])]),
					E('tbody', {}, results.map((r) => E('tr', {}, [
						E('td', {}, [fmtTs(r.ts)]),
						E('td', { class: 'fx-down' }, [`↓ ${num(r.downMbps).toFixed(1)} Mbps`]),
						E('td', { class: 'fx-up' }, [`↑ ${num(r.upMbps).toFixed(1)} Mbps`]),
						E('td', {}, [r.loadedPingMs > 0 ? `${r.loadedPingMs} ms loaded` : `${r.pingMs || 0} ms`]),
						E('td', {}, [`${r.backend || '—'} · ${r.server || '—'}`])
					])))
				])]) : E('p', { class: 'fx-note' }, [_('No speed tests recorded yet.')])
			]),
			card(_('Internet Downtime Log'), E('div', { class: 'fx-actions' }, [
				events.length ? E('span', { class: 'fx-badge' }, [`${events.length} ${_('events')}`]) : '',
				events.length ? E('button', { type: 'button', class: 'btn sm', click: () => downloadCsv('downtime-log.csv', [['timestamp', 'event', 'interface', 'duration_sec', 'source', 'details'], ...events.map((e) => [new Date(e.ts * 1000).toISOString(), e.action, e.iface, e.durationSec, e.source, e.ip])]) }, [_('Export CSV')]) : '',
				events.length ? E('button', { type: 'button', class: 'btn sm', click: async () => { if (confirm(_('Clear downtime log?'))) { await callMonClear('downtime'); this.loadSpeed(); } } }, [_('Clear')]) : ''
			]), [
				events.length ? E('div', { class: 'fx-tbl-wrap' }, [E('table', { class: 'fx-tbl' }, [
					E('thead', {}, [E('tr', {}, [E('th', {}, [_('Time')]), E('th', {}, [_('Event')]), E('th', {}, [_('Interface')]), E('th', {}, [_('Duration')]), E('th', {}, [_('Details')])])]),
					E('tbody', {}, events.map((e) => E('tr', {}, [
						E('td', {}, [fmtTs(e.ts)]),
						E('td', {}, [E('span', { class: `fx-badge ${e.action === 'up' ? 'ok' : 'err'}` }, [e.action === 'up' ? _('Connected') : _('Disconnected')])]),
						E('td', {}, [`${e.iface || '—'}${e.source ? ` (${e.source})` : ''}`]),
						E('td', {}, [fmtDur(e.durationSec)]),
						E('td', {}, [e.ip || '—'])
					])))
				])]) : E('p', { class: 'fx-note' }, [_('No outage events logged yet.')])
			])
		]);
	},

	/* ── Tab 3: Usage History ── */
	async loadUsage() {
		dom.content(this.body, E('p', { class: 'fx-note' }, [_('Loading usage history…')]));
		const [hasVn, vnExec, dump, nlbwExec] = await Promise.all([
			fileExists('/usr/bin/vnstat'),
			fs.exec_direct('/usr/bin/vnstat', ['--json'], 'text').catch(() => null),
			callIfaceDump().catch(() => null),
			fs.exec_direct('/usr/sbin/nlbw', ['-c', 'json', '-g', 'ip,mac', '-o', 'rx_bytes'], 'text').catch(() => null)
		]);
		await uci.load('vnstat').catch(() => null);
		const vnSec = uci.sections('vnstat', 'vnstat')[0];
		const rawTracked = vnSec?.interface;
		const tracked = (Array.isArray(rawTracked) ? rawTracked : typeof rawTracked === 'string' ? rawTracked.trim().split(/\s+/) : []).filter((x) => x && x !== 'lo');
		const avail = [];
		const addIf = (n) => { if (n && n !== 'lo' && !avail.includes(n)) avail.push(n); };
		addIf(this.wanDev);
		for (const i of dump?.interface || []) { addIf(i.l3_device); addIf(i.device); }
		for (const t of tracked) addIf(t);

		let vn = { installed: hasVn, iface: '', tracked, avail, today: { rx: 0, tx: 0 }, month: { rx: 0, tx: 0 }, days: [], weeks: [], months: [], years: [] };
		if (hasVn && vnExec) {
			try {
				const j = JSON.parse(vnExec);
				const list = Array.isArray(j?.interfaces) ? j.interfaces : [];
				const pick = list.find((i) => i?.name === this.wanDev) || list.find((i) => tracked.includes(i?.name)) || list.find((i) => i?.name && i.name !== 'lo') || list[0];
				if (pick?.traffic) {
					const t = pick.traffic;
					const dArr = Array.isArray(t.day) ? t.day : (Array.isArray(t.days) ? t.days : []);
					const mArr = Array.isArray(t.month) ? t.month : (Array.isArray(t.months) ? t.months : []);
					const yArr = Array.isArray(t.year) ? t.year : (Array.isArray(t.years) ? t.years : []);
					vn.iface = pick.name || '';
					vn.days = dArr.map((d) => ({ label: `${String(d.date?.day || '').padStart(2, '0')}/${String(d.date?.month || '').padStart(2, '0')}`, rx: num(d.rx), tx: num(d.tx) })).slice(-30);
					vn.weeks = weeklyUsage(dArr).slice(-12);
					vn.months = mArr.map((m) => ({ label: MONTHS[m.date?.month] || String(m.date?.month || ''), rx: num(m.rx), tx: num(m.tx) })).slice(-12);
					vn.years = yArr.filter((y) => y?.date?.year).map((y) => ({ label: String(y.date.year), rx: num(y.rx), tx: num(y.tx) }));
					const ld = dArr[dArr.length - 1] || {}, lm = mArr[mArr.length - 1] || {};
					vn.today = { rx: num(ld.rx), tx: num(ld.tx) };
					vn.month = { rx: num(lm.rx), tx: num(lm.tx) };
				}
			} catch (_) {}
		}

		let perdev = { installed: false, rows: [] };
		if (nlbwExec && nlbwExec.trim()) {
			try {
				const j = JSON.parse(nlbwExec);
				const cols = j.columns || [], dataRows = j.data || [];
				const iIp = cols.indexOf('ip'), iMac = cols.indexOf('mac'), iRx = cols.indexOf('rx_bytes'), iTx = cols.indexOf('tx_bytes');
				const byMac = new Map((this.snap?.clients || []).map((c) => [String(c.mac).toUpperCase(), c.display || c.name]));
				const byIp = new Map((this.snap?.clients || []).map((c) => [c.ip, c.display || c.name]));
				perdev = {
					installed: true,
					rows: dataRows.map((r) => {
						const ip = iIp >= 0 ? String(r[iIp] ?? '') : '', mac = iMac >= 0 ? String(r[iMac] ?? '').toUpperCase() : '';
						return { name: byMac.get(mac) || byIp.get(ip) || ip || mac || 'unknown', ip, mac, rx: iRx >= 0 ? num(r[iRx]) : 0, tx: iTx >= 0 ? num(r[iTx]) : 0 };
					}).filter((r) => r.rx || r.tx).sort((a, b) => (b.rx + b.tx) - (a.rx + a.tx)).slice(0, 50)
				};
			} catch (_) {}
		}
		this.usageVn = vn;
		this.usageDev = perdev;
		if (!this.pickedIfaces.length) this.pickedIfaces = tracked.length ? tracked.slice() : avail.slice(0, 1);
		this.drawUsage();
	},

	drawUsage() {
		const vn = this.usageVn, dev = this.usageDev;
		const series = vn[this.usageSpan] || [];
		const peak = Math.max(1, ...series.map((p) => p.rx + p.tx));
		const latest = (a) => a[a.length - 1] || { rx: 0, tx: 0 };
		const totals = [
			[_('Today'), vn.today],
			[_('This week'), latest(vn.weeks)],
			[_('This month'), vn.month],
			[_('This year'), latest(vn.years)]
		];
		const saveVn = async () => {
			if (!this.pickedIfaces.length) return;
			const sec = uci.sections('vnstat', 'vnstat')[0]?.['.name'] || uci.add('vnstat', 'vnstat');
			uci.set('vnstat', sec, 'interface', this.pickedIfaces);
			uci.set('vnstat', sec, 'enabled', '1');
			await uci.save();
			await uci.apply();
			await callRcInit('vnstat', 'enable').catch(() => null);
			await callRcInit('vnstat', 'restart').catch(() => null);
			this.usageEditing = false;
			this.loadUsage();
		};
		const tile = (lbl, p) => E('div', { class: 'fx-uh-tile' }, [
			E('div', { class: 'fx-stat-k' }, [lbl]),
			E('div', { class: 'fx-stat-v' }, [p ? data.fmtBytes(p.rx + p.tx) : '—']),
			E('div', { class: 'fx-stat-s' }, p ? [
				E('span', { class: 'fx-uh-dn' }, [`↓ ${data.fmtBytes(p.rx)}`]), ' · ',
				E('span', { class: 'fx-uh-up' }, [`↑ ${data.fmtBytes(p.tx)}`])
			] : ['—'])
		]);
		const hasData = vn.installed && series.length > 0;
		dom.content(this.body, [
			E('div', { class: 'fx-head' }, [
				E('div', {}, [E('h2', {}, [_('Usage History')]), E('p', {}, [_('How much data your internet and your devices have used over time.')])]),
				hasData ? E('button', { type: 'button', class: 'btn', click: () => downloadCsv(`usage-${this.usageSpan}.csv`, [['period', 'download_bytes', 'upload_bytes', 'total_bytes'], ...series.map((p) => [p.label, p.rx, p.tx, p.rx + p.tx])]) }, [_('Export CSV')]) : ''
			]),
			card(_('Internet usage'), E('div', { class: 'fx-actions' }, [
				E('span', { class: 'fx-sub' }, [vn.iface || (vn.installed ? _('vnstat2') : 'vnstat')]),
				vn.installed && vn.avail.length ? E('button', { type: 'button', class: 'btn sm', click: () => { this.usageEditing = !this.usageEditing; this.drawUsage(); } }, [this.usageEditing ? _('Hide interfaces') : _('Interfaces')]) : ''
			]), [
				!vn.installed ? E('div', { class: 'fx-actions', style: 'justify-content:space-between;margin-bottom:14px' }, [
					E('p', { class: 'fx-note' }, [_('Install the vnstat2 (or vnstat) package to keep a history of internet data use across reboots.')]),
					E('a', { class: 'btn sm primary', href: L.url('admin/system/package-manager') }, [_('Open Software ›')])
				]) : '',
				vn.installed && (this.usageEditing || (!vn.tracked.length && !series.length)) ? E('div', { style: 'margin-bottom:14px' }, [
					E('div', { class: 'fx-ifaces' }, vn.avail.map((n) => E('button', {
						type: 'button', class: this.pickedIfaces.includes(n) ? 'on' : '',
						click: () => {
							this.pickedIfaces = this.pickedIfaces.includes(n) ? this.pickedIfaces.filter((x) => x !== n) : this.pickedIfaces.concat(n);
							this.drawUsage();
						}
					}, [n]))),
					E('div', { class: 'fx-actions', style: 'margin-top:8px' }, [E('button', { type: 'button', class: 'btn sm primary', disabled: !this.pickedIfaces.length ? '' : null, click: saveVn }, [_('Save & restart vnstat')])])
				]) : '',
				E('div', { class: 'fx-uh-tiles' }, totals.map(([lbl, p]) => tile(lbl, hasData ? p : null))),
				E('div', { style: 'display:flex;justify-content:center;margin:0 auto 10px' }, [
					cui.cap([{ id: 'days', label: _('Daily') }, { id: 'weeks', label: _('Weekly') }, { id: 'months', label: _('Monthly') }, { id: 'years', label: _('Yearly') }], this.usageSpan, (s) => { this.usageSpan = s; this.drawUsage(); }, 'u-cap-sm')
				]),
				E('div', { class: 'fx-legend', style: 'margin-bottom:12px' }, [
					E('span', {}, [E('i', { style: 'background:#16a34a' }), _('Download')]),
					E('span', {}, [E('i', { style: 'background:#2563eb' }), _('Upload')])
				]),
				hasData ? E('div', { class: 'fx-bars' }, series.map((p, idx) => E('div', { class: 'fx-bar-col' }, [
					E('div', { class: 'fx-bar-tip' }, [
						E('strong', {}, [`${p.label} · ${data.fmtBytes(p.rx + p.tx)}`]),
						E('br'),
						E('span', { class: 'fx-uh-dn' }, [`↓ ${data.fmtBytes(p.rx)}`]), ' · ',
						E('span', { class: 'fx-uh-up' }, [`↑ ${data.fmtBytes(p.tx)}`])
					]),
					E('div', { class: 'fx-bar-stack' }, [
						E('i', { class: 'up', style: `height:${Math.round(p.tx / peak * 100)}%` }),
						E('i', { class: 'dn', style: `height:${Math.max(p.rx ? 1 : 0, Math.round(p.rx / peak * 100))}%` })
					]),
					E('span', { class: 'fx-bar-lbl' }, [series.length > 14 && idx % 2 === 1 ? '' : p.label])
				]))) : (vn.installed ? E('div', { class: 'fx-actions', style: 'justify-content:center;padding:24px 0' }, [
					E('p', { class: 'fx-note' }, [_('Waiting for vnstatd to record its first sample (updates every few minutes).')]),
					E('button', { type: 'button', class: 'btn sm', click: () => this.loadUsage() }, [_('Refresh')])
				]) : '')
			].filter(Boolean)),
			card(_('By device'), E('span', { class: 'fx-sub' }, ['nlbwmon']), [
				!dev.installed ? E('p', { class: 'fx-note' }, [_('Install the nlbwmon package to see how much each device has used.')]) :
				!dev.rows.length ? E('p', { class: 'fx-note' }, [_('No per-device usage recorded yet.')]) :
				E('div', { class: 'fx-tbl-wrap' }, [E('table', { class: 'fx-tbl' }, [
					E('thead', {}, [E('tr', {}, [E('th', {}, [_('Device')]), E('th', {}, [_('Download')]), E('th', {}, [_('Upload')]), E('th', {}, [_('Total')])])]),
					E('tbody', {}, dev.rows.map((r) => E('tr', {}, [
						E('td', {}, [r.name]),
						E('td', { class: 'fx-down' }, [data.fmtBytes(r.rx)]),
						E('td', { class: 'fx-up' }, [data.fmtBytes(r.tx)]),
						E('td', {}, [E('strong', {}, [data.fmtBytes(r.rx + r.tx)])])
					])))
				])])
			])
		]);
	},

	/* ── Tab 4: SQM ── */
	async loadSqm() {
		dom.content(this.body, E('p', { class: 'fx-note' }, [_('Loading SQM configuration…')]));
		const [hasRunner, devStatus, rcList] = await Promise.all([
			fileExists('/usr/lib/sqm/run.sh'),
			callDevStatus().catch(() => ({})),
			callRcList().catch(() => ({}))
		]);
		await uci.load('sqm').catch(() => null);
		const sec = uci.sections('sqm', 'queue')[0];
		const iface = sec?.interface || this.wanDev || '';
		const shaping = iface ? await fileExists(`/var/run/sqm/${iface}.state`) : false;
		const devices = [...new Set([this.wanDev, iface, ...Object.keys(devStatus || {})].filter((n) => n && n !== 'lo'))];
		this.sqmState = {
			installed: hasRunner && !!sec || hasRunner,
			running: !!(rcList?.sqm?.running || (sec?.enabled === '1' && shaping)),
			id: sec?.['.name'] || null,
			interface: iface,
			enabled: sec?.enabled === '1',
			downMbps: sec?.download ? Math.round((num(sec.download) / 1000) * 10) / 10 : 0,
			upMbps: sec?.upload ? Math.round((num(sec.upload) / 1000) * 10) / 10 : 0,
			script: sec?.script || 'piece_of_cake.qos',
			linklayer: ['ethernet', 'atm'].includes(sec?.linklayer) ? sec.linklayer : 'none',
			overhead: sec?.overhead || '',
			devices
		};
		this.drawSqm();
	},

	drawSqm() {
		const q = this.sqmState;
		if (!q.installed) {
			return dom.content(this.body, [
				E('div', { class: 'fx-head' }, [E('div', {}, [E('h2', {}, [_('SQM')]), E('p', {}, [_('Smart Queue Management (CAKE) to reduce bufferbloat.')])])]),
				card(_('SQM not installed'), null, [E('p', { class: 'fx-note' }, [_('Install sqm-scripts to shape upload and download traffic and reduce latency under load.')])])
			]);
		}
		const enIn = E('input', { type: 'checkbox', checked: q.enabled ? '' : null });
		const ifSel = E('select', { class: 'cbi-input-select' }, q.devices.map((d) => E('option', { value: d, selected: d === q.interface ? '' : null }, [d])));
		const dnIn = E('input', { type: 'number', min: 0, step: 0.1, class: 'cbi-input-text', value: String(q.downMbps) });
		const upIn = E('input', { type: 'number', min: 0, step: 0.1, class: 'cbi-input-text', value: String(q.upMbps) });
		const scSel = E('select', { class: 'cbi-input-select' }, [
			E('option', { value: 'piece_of_cake.qos', selected: q.script === 'piece_of_cake.qos' ? '' : null }, ['piece_of_cake.qos (Simple)']),
			E('option', { value: 'layer_cake.qos', selected: q.script === 'layer_cake.qos' ? '' : null }, ['layer_cake.qos (Prioritised)'])
		]);
		const llSel = E('select', { class: 'cbi-input-select' }, [
			E('option', { value: 'none', selected: q.linklayer === 'none' ? '' : null }, [_('None')]),
			E('option', { value: 'ethernet', selected: q.linklayer === 'ethernet' ? '' : null }, ['Ethernet (VDSL / Fiber / Cable)']),
			E('option', { value: 'atm', selected: q.linklayer === 'atm' ? '' : null }, ['ATM (ADSL)'])
		]);
		const ohIn = E('input', { type: 'number', min: 0, class: 'cbi-input-text', value: q.overhead, placeholder: '44' });
		const statusEl = E('p', { class: 'fx-note', role: 'status' });
		const save = async () => {
			if (!ifSel.value) { statusEl.className = 'fx-err'; statusEl.textContent = _('Choose an interface first.'); return; }
			const sid = q.id || uci.add('sqm', 'queue');
			uci.set('sqm', sid, 'interface', ifSel.value);
			uci.set('sqm', sid, 'enabled', enIn.checked ? '1' : '0');
			uci.set('sqm', sid, 'download', String(Math.max(0, Math.round(num(dnIn.value) * 1000))));
			uci.set('sqm', sid, 'upload', String(Math.max(0, Math.round(num(upIn.value) * 1000))));
			uci.set('sqm', sid, 'script', scSel.value);
			uci.set('sqm', sid, 'linklayer', llSel.value);
			if (!q.id) uci.set('sqm', sid, 'qdisc', 'cake');
			if (llSel.value !== 'none' && /^\d+$/.test(ohIn.value.trim())) uci.set('sqm', sid, 'overhead', ohIn.value.trim());
			else uci.unset('sqm', sid, 'overhead');
			statusEl.className = 'fx-note'; statusEl.textContent = _('Applying SQM settings…');
			try {
				await uci.save();
				await uci.apply();
				await fs.exec_direct('/etc/init.d/sqm', ['restart'], 'text').catch(() => null);
				this.loadSqm();
			} catch (e) {
				statusEl.className = 'fx-err'; statusEl.textContent = e?.message || _('Could not save SQM settings.');
			}
		};
		dom.content(this.body, [
			E('div', { class: 'fx-head' }, [
				E('div', {}, [E('h2', {}, [_('SQM')]), E('p', {}, [_('Set download and upload slightly below your measured speed test result to reduce bufferbloat.')])]),
				E('span', { class: `fx-badge ${q.running ? 'ok' : ''}` }, [q.running ? _('Running') : _('Stopped')])
			]),
			card(_('Queue Configuration'), null, [
				E('label', { class: 'fx-check', style: 'margin-bottom:12px' }, [enIn, _('Enable SQM')]),
				E('div', { class: 'fx-form' }, [
					E('label', { class: 'fx-field' }, [_('Interface'), ifSel]),
					E('label', { class: 'fx-field' }, [_('Queue script'), scSel]),
					E('label', { class: 'fx-field' }, [_('Download (Mbps, 0 = unlimited)'), dnIn]),
					E('label', { class: 'fx-field' }, [_('Upload (Mbps, 0 = unlimited)'), upIn]),
					E('label', { class: 'fx-field' }, [_('Link layer adaptation'), llSel]),
					E('label', { class: 'fx-field' }, [_('Overhead (bytes)'), ohIn])
				]),
				E('div', { class: 'fx-actions', style: 'margin-top:12px' }, [
					E('button', { type: 'button', class: 'btn primary', click: save }, [_('Save & Apply')]),
					statusEl
				])
			])
		]);
	},

	handleSave: null, handleSaveApply: null, handleReset: null
});
