'use strict';
'require baseclass';
'require ui';
/*
 * Cortex theme navigation: the icon rail (Cortex views, Settings, Logs),
 * the settings navigation that groups every other LuCI page, capsule tabs
 * for the third menu level, the user menu and the phone side sheet.
 * Licensed to the public under the Apache License 2.0.
 */

/* [ menu node under admin, icon, label, group ]. The 10.6 classic rail
   order: Dashboard, Topology, Devices, Client Devices, Ports, AirView,
   Insights, Admins, then Settings and Logs below the divider. AirView and
   Admins open the router's real counterparts (see RAIL_ALIAS). */
const RAIL = [
	[ 'dashboard', 'gauge', _('Dashboard'), 0 ],
	[ 'topology', 'waypoints', _('Topology'), 0 ],
	[ 'devices', 'router', _('Devices'), 0 ],
	[ 'clients', 'monitor-smartphone', _('Client Devices'), 0 ],
	[ 'ports', 'ethernet-port', _('Ports'), 0 ],
	[ 'airview', 'radio-tower', _('AirView'), 0 ],
	[ 'insights', 'chart-column', _('Insights'), 0 ],
	[ 'traffic', 'chart-line', _('Traffic & SQM'), 0 ],
	[ 'map', 'globe', _('Data Map'), 0 ],
	[ 'adblock-lean', 'adblock', _('Adblock-lean-plus'), 0 ],
	[ 'admins', 'users-round', _('Admins'), 0 ],
	[ 'settings', 'settings', _('Settings'), 1 ],
	[ 'status/overview', 'layers', _('Advanced (LuCI)'), 1 ],
	[ 'status/logs', 'scroll-text', _('Logs'), 1 ]
];

/* Rail slots without a Cortex view of their own: the first installed page
   wins. AirView is the radio spectrum view (LuCI's channel analysis, else
   the WiFi settings); Admins is the local administrator account. */
const RAIL_ALIAS = {
	airview: [ 'status/channel_analysis', 'settings/wifi' ],
	'adblock-lean': [ 'services/adblock-lean/overview', 'services/adblock-lean', 'settings/protection' ],
	admins: [ 'settings/management#password', 'system/admin' ]
};

/* Nodes that are not settings pages. */
const NOT_SETTINGS = { dashboard: 1, topology: 1, devices: 1, clients: 1, ports: 1, insights: 1, traffic: 1, map: 1, logout: 1 };

/*
 * Settings groups. A page goes to the first group listing its exact path
 * ("cat/page"); failing that, to the first group listing its category
 * ("cat"); failing that, to Other, so no installed page is ever hidden.
 */
const GROUPS = [
	[ 'overview', 'layout-grid', _('Overview'), [ 'status/overview' ] ],
	[ 'wifi', 'wifi', _('WiFi'), [ 'network/wireless', 'status/channel_analysis' ] ],
	[ 'networks', 'network', _('Networks'), [ 'network/network', 'network/switch-vlan', 'network/switch', 'network/dhcp', 'network/dns', 'network/routes', 'network' ] ],
	[ 'internet', 'globe', _('Internet'), [ 'network/diagnostics', 'services/ddns' ] ],
	[ 'vpn', 'lock', _('VPN'), [ 'status/wireguard', 'vpn' ] ],
	[ 'security', 'shield', _('Security'), [ 'network/firewall', 'services/adblock-fast', 'services/adblock', 'services/banip' ] ],
	[ 'traffic', 'chart-line', _('Traffic'), [ 'network/sqm', 'services/nlbw', 'status/realtime', 'statistics' ] ],
	[ 'services', 'layers', _('Services'), [ 'services' ] ],
	[ 'system', 'server-cog', _('System'), [ 'system' ] ],
	[ 'status', 'activity', _('Status'), [ 'status' ] ],
	[ 'other', 'puzzle', _('Other'), [] ]
];

/* A divider follows these groups. */
const SEP_AFTER = { overview: 1, traffic: 1 };

/* Native EasyWRT sections precede the installed LuCI pages. */
const NATIVE_SECTION = { overview: 0, storage: 3, policy: 2, management: 3 };
const NATIVE_ICON = { overview: 'binoculars', wifi: 'wifi', accesspoints: 'wifi', activity: 'globe', protection: 'shield', storage: 'hard-drive', profiles: 'settings', networks: 'network', internet: 'globe',
	policy: 'list', zones: 'grid-2x2', objects: 'box', table: 'list-checks', routing: 'route',
	management: 'server-cog' };

/* Icons for Advanced (LuCI) submenu items, matched by key or title keywords. */
const SUB_ICON = {
	'status/overview': 'layout-grid',
	'network/wireless': 'wifi',
	'status/channel_analysis': 'radio-tower',
	'network/network': 'ethernet-port',
	'network/switch': 'cable',
	'network/switch-vlan': 'cable',
	'network/dhcp': 'list',
	'network/dns': 'globe',
	'network/routes': 'route',
	'network/diagnostics': 'scan',
	'services/ddns': 'globe',
	'status/wireguard': 'lock',
	'network/firewall': 'shield',
	'services/adblock-fast': 'ban',
	'services/adblock': 'ban',
	'services/adblock-lean': 'ban',
	'services/banip': 'shield',
	'network/sqm': 'gauge',
	'services/nlbw': 'chart-column',
	'status/realtime': 'activity',
	'statistics': 'chart-line',
	'system/system': 'settings',
	'system/admin': 'key-round',
	'system/opkg': 'box',
	'system/package-manager': 'box',
	'system/plugins': 'puzzle',
	'system/startup': 'power',
	'system/crontab': 'calendar-days',
	'system/mounts': 'hard-drive',
	'system/leds': 'sun',
	'system/flash': 'hard-drive-download',
	'system/reboot': 'rotate-ccw',
	'status/routes': 'route',
	'status/iptables': 'shield',
	'status/nftables': 'shield',
	'status/logs': 'scroll-text',
	'status/processes': 'cpu'
};

function subIcon(p, fallback) {
	if (SUB_ICON[p.key]) return SUB_ICON[p.key];
	const t = `${p.key} ${p.title}`.toLowerCase();
	if (/wireguard|vpn/.test(t)) return 'lock';
	if (/tailscale|mesh/.test(t)) return 'waypoints';
	if (/adblock|banip|block/.test(t)) return 'ban';
	if (/mwan|multiwan|failover/.test(t)) return 'split';
	if (/wifi|wireless/.test(t)) return 'wifi';
	if (/channel|radio|scan/.test(t)) return 'radio-tower';
	if (/dhcp/.test(t)) return 'list';
	if (/dns|ddns/.test(t)) return 'globe';
	if (/route/.test(t)) return 'route';
	if (/firewall|nft|iptab/.test(t)) return 'shield';
	if (/sqm|qos/.test(t)) return 'gauge';
	if (/bandwidth|nlbw|graph|stat|realtime/.test(t)) return 'chart-column';
	if (/log/.test(t)) return 'scroll-text';
	if (/process|cpu/.test(t)) return 'cpu';
	if (/admin|ssh|password|key/.test(t)) return 'key-round';
	if (/plugin/.test(t)) return 'puzzle';
	if (/software|package|opkg|apk/.test(t)) return 'box';
	if (/startup|boot/.test(t)) return 'power';
	if (/cron|schedule/.test(t)) return 'calendar-days';
	if (/mount|storage|usb|disk/.test(t)) return 'hard-drive';
	if (/led/.test(t)) return 'sun';
	if (/flash|backup|firmware/.test(t)) return 'hard-drive-download';
	if (/reboot|restart/.test(t)) return 'rotate-ccw';
	if (/diag|ping/.test(t)) return 'scan';
	if (/interface|port|switch|vlan/.test(t)) return 'ethernet-port';
	return fallback || 'settings';
}

function media() {
	return L.env.media || document.body.getAttribute('data-media');
}

function icon(name, cls) {
	const ns = 'http://www.w3.org/2000/svg';
	const svg = document.createElementNS(ns, 'svg');
	const use = document.createElementNS(ns, 'use');

	svg.setAttribute('class', cls || 'cx-icon');
	svg.setAttribute('aria-hidden', 'true');
	use.setAttribute('href', `${media()}/icons.svg?v=${L.env.resource_version || 0}#i-${name}`);
	svg.appendChild(use);

	return svg;
}

function byId(id) {
	return document.getElementById(id);
}

function store(k, v) {
	try {
		if (v === undefined)
			return localStorage.getItem(k);
		localStorage.setItem(k, v);
	}
	catch (e) {}
	return null;
}

return baseclass.extend({
	__init__() {
		this.bindChrome();
		return ui.menu.load().then((tree) => this.render(tree));
	},

	bindChrome() {
		const body = document.body;
		const user = byId('u-user');
		const themeBtn = byId('u-theme');
		const menu = byId('u-usermenu');
		const scrim = byId('u-scrim');
		const root = document.documentElement;

		const closeMenu = () => {
			if (!menu || menu.hidden)
				return;

			menu.hidden = true;
			user.setAttribute('aria-expanded', 'false');
		};

		const syncMode = () => {
			const m = root.getAttribute('data-cx-mode') || 'auto';

			menu?.querySelectorAll('[data-mode]').forEach((b) =>
				b.setAttribute('aria-pressed', String(b.getAttribute('data-mode') == m)));
		};

		themeBtn?.addEventListener('click', () => {
			if (typeof window.cortexSetMode == 'function') {
				const dark = root.getAttribute('data-darkmode') == 'true';
				window.cortexSetMode(dark ? 'light' : 'dark');
				syncMode();
			}
		});

		user?.addEventListener('click', (ev) => {
			ev.stopPropagation();
			menu.hidden = !menu.hidden;
			user.setAttribute('aria-expanded', String(!menu.hidden));
			syncMode();
		});

		menu?.addEventListener('click', (ev) => {
			const b = ev.target.closest('[data-mode]');
			const acc = ev.target.closest('[data-accent]');

			ev.stopPropagation();

			if (b && typeof window.cortexSetMode == 'function') {
				window.cortexSetMode(b.getAttribute('data-mode'));
				syncMode();
			}
			if (acc && typeof window.cortexSetAccent == 'function') {
				const hex = acc.getAttribute('data-accent');
				window.cortexSetAccent(hex);
				menu.querySelectorAll('[data-accent]').forEach((x) =>
					x.setAttribute('aria-pressed', String(x === acc)));
			}
		});

		/* Prefetch safe hovered navigation links (never action URLs like logout/reboot) */
		const prefetched = new Set();
		const UNSAFE_PREFETCH = /\/(logout|reboot|poweroff|halt|reset|download|delete|remove|apply)(\/|$|\?|#)/i;
		document.addEventListener('pointerenter', (ev) => {
			const a = ev.target?.closest?.('a[href*="/cgi-bin/luci/"]');
			if (!a || prefetched.has(a.href)) return;
			if (!a.closest('#u-rail, #u-side') || UNSAFE_PREFETCH.test(a.href)) return;
			prefetched.add(a.href);
			const link = document.createElement('link');
			link.rel = 'prefetch';
			link.href = a.href;
			document.head.appendChild(link);
		}, true);

		/* Command palette (Ctrl+K / Cmd+K) */
		let palette = null, pInput = null, pList = null, pIdx = 0;
		const collectItems = () => {
			const seen = new Set(), out = [];
			document.querySelectorAll('#u-rail a[href], #u-side a[href], #u-usermenu a[href]').forEach((a) => {
				const href = a.href, label = (a.textContent || a.getAttribute('aria-label') || '').trim();
				if (!label || !href || seen.has(href)) return;
				seen.add(href);
				out.push({ label, href, hint: a.closest('#u-rail') ? _('Main') : a.closest('#u-side') ? _('Settings') : _('Menu') });
			});
			return out;
		};
		const renderPalette = (q) => {
			const query = (q || '').trim().toLowerCase();
			const matches = collectItems().filter((x) => !query || x.label.toLowerCase().includes(query) || x.href.toLowerCase().includes(query)).slice(0, 12);
			pIdx = Math.min(pIdx, Math.max(0, matches.length - 1));
			pList.replaceChildren(...matches.map((m, i) => {
				const a = document.createElement('a');
				a.className = 'u-cmdk-item' + (i === pIdx ? ' active' : '');
				a.href = m.href;
				a.append(document.createTextNode(m.label));
				const s = document.createElement('small');
				s.textContent = m.hint;
				a.append(s);
				return a;
			}));
		};
		const closePalette = () => { if (palette) palette.hidden = true; };
		const openPalette = () => {
			if (!palette) {
				palette = document.createElement('div');
				palette.id = 'u-cmdk';
				palette.hidden = true;
				palette.innerHTML = '<div class="u-cmdk-box"><input class="u-cmdk-in" type="search" placeholder="Jump to any page or setting…"><div class="u-cmdk-list"></div></div>';
				document.body.appendChild(palette);
				pInput = palette.querySelector('.u-cmdk-in');
				pList = palette.querySelector('.u-cmdk-list');
				palette.addEventListener('click', (ev) => { if (ev.target === palette) closePalette(); });
				pInput.addEventListener('input', () => { pIdx = 0; renderPalette(pInput.value); });
				pInput.addEventListener('keydown', (ev) => {
					const items = pList.querySelectorAll('.u-cmdk-item');
					if (ev.key === 'ArrowDown' && items.length) { ev.preventDefault(); pIdx = (pIdx + 1) % items.length; renderPalette(pInput.value); }
					else if (ev.key === 'ArrowUp' && items.length) { ev.preventDefault(); pIdx = (pIdx - 1 + items.length) % items.length; renderPalette(pInput.value); }
					else if (ev.key === 'Enter' && items[pIdx]) { ev.preventDefault(); location.href = items[pIdx].href; }
					else if (ev.key === 'Escape') { closePalette(); }
				});
			}
			pInput.value = '';
			pIdx = 0;
			renderPalette('');
			palette.hidden = false;
			setTimeout(() => pInput.focus(), 10);
		};
		byId('u-cmdk-btn')?.addEventListener('click', openPalette);
		document.addEventListener('keydown', (ev) => {
			if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === 'k') {
				ev.preventDefault();
				if (palette && !palette.hidden) closePalette(); else openPalette();
			}
		});

		document.addEventListener('click', closeMenu);
		scrim?.addEventListener('click', () => body.classList.remove('u-side-open'));
		document.addEventListener('keydown', (ev) => {
			if (ev.key == 'Escape') {
				closeMenu();
				body.classList.remove('u-side-open');
			}
		});
	},

	render(tree) {
		const admin = ui.menu.getChildren(tree).filter((m) => m.name == 'admin')[0];

		if (!admin)
			return;

		const path = L.env.dispatchpath || [];
		const cats = ui.menu.getChildren(admin);
		const pages = this.settingsPages(cats);
		const native = pages.filter((p) => p.cat == 'settings');
		const groups = this.groupPages(pages.filter((p) => p.cat != 'settings'));
		const first = native[0] || (groups.length ? groups[0].pages[0] : null);

		this.renderRail(cats, path, first, admin, groups);

		if (byId('u-snav-list'))
			this.renderSettingsNav(groups, path, native);

		this.renderTabs(tree, path);
	},

	/* Every LuCI page that belongs under Settings, as { key, url, title }. */
	settingsPages(cats) {
		const out = [];

		cats.forEach((cat) => {
			if (NOT_SETTINGS[cat.name])
				return;

			const kids = ui.menu.getChildren(cat);

			if (!kids.length) {
				out.push({ key: cat.name, cat: cat.name, url: L.url('admin', cat.name), title: _(cat.title) });
				return;
			}

			kids.forEach((kid) => {
				const key = `${cat.name}/${kid.name}`;
				/* a native section with pages of its own (Policy Engine) */
				const sub = cat.name == 'settings' ? ui.menu.getChildren(kid).map((k) => ({
					key: `${key}/${k.name}`, name: k.name, url: L.url('admin', cat.name, kid.name, k.name), title: _(k.title) })) : [];

				if (!NOT_SETTINGS[key])
					out.push({ key: key, cat: cat.name, url: L.url('admin', cat.name, kid.name), title: _(kid.title), kids: sub.length ? sub : null });
			});
		});

		return out;
	},

	groupPages(pages) {
		const groups = GROUPS.map(([ name, ic, title, keys ]) => ({ name, icon: ic, title, keys, pages: [] }));
		const byGroup = (p) =>
			groups.filter((g) => g.keys.indexOf(p.key) >= 0)[0] ||
			groups.filter((g) => g.keys.indexOf(p.cat) >= 0)[0] ||
			groups[groups.length - 1];

		pages.forEach((p) => byGroup(p).pages.push(p));

		/* Keep the order of the group's list, then the menu order. */
		groups.forEach((g) => {
			const rank = (p) => { const i = g.keys.indexOf(p.key); return i < 0 ? 999 : i; };
			g.pages = g.pages.map((p, i) => [ rank(p), i, p ]).sort((a, b) => a[0] - b[0] || a[1] - b[1]).map((x) => x[2]);
		});

		return groups.filter((g) => g.pages.length);
	},

	renderRail(cats, path, firstSettings, admin, groups = []) {
		const top = byId('u-railtop');
		const bot = byId('u-railbot');
		const has = Object.create(null);

		if (!top || !bot)
			return;

		cats.forEach((c) => {
			has[c.name] = c;

			const logs = c.name == 'status' ? ui.menu.getChildren(c).filter((k) => k.name == 'logs')[0] : null;

			/* The Cortex event list, when installed, is the Logs landing tab. */
			if (logs)
				has['status/logs'] = ui.menu.getChildren(c.children?.logs || logs).some((k) => k.name == 'events') ? 'status/logs/events' : 'status/logs';
		});

		const node = (key) => key.split('/').reduce((n, k) => n && ui.menu.getChildren(n).find((c) => c.name == k), admin);

		RAIL.forEach(([ name, ic, label, group ]) => {
			let href, active;

			if (RAIL_ALIAS[name]) {
				const to = RAIL_ALIAS[name].find((k) => node(k.split('#')[0]));

				if (!to)
					return;

				const [ key, frag ] = to.split('#');

				href = L.url.apply(L, [ 'admin' ].concat(key.split('/'))) + (frag ? `#${frag}` : '');
				active = !frag && (name == 'adblock-lean' && path[1] == 'services' && path[2] == 'adblock-lean'
					? true
					: key.split('/').every((p, i) => path[i + 1] == p));
			}
			else if (name == 'status/overview') {
				if (!groups.length && !node('status/overview'))
					return;

				href = L.url('admin', 'status', 'overview');
				active = document.body.classList.contains('u-k-set') && path[1] != 'settings' &&
					!(path[1] == 'status' && path[2] == 'channel_analysis') && !(path[1] == 'system' && path[2] == 'admin') &&
					!(path[1] == 'status' && path[2] == 'logs');
			}
			else if (name == 'settings') {
				if (!firstSettings)
					return;

				href = firstSettings.url;
				active = document.body.classList.contains('u-k-set') && path[1] == 'settings';
			}
			else if (!has[name]) {
				return;
			}
			else {
				const parts = name.split('/');

				href = L.url.apply(L, [ 'admin' ].concat(typeof has[name] == 'string' ? has[name].split('/') : parts));
				active = parts.every((p, i) => path[i + 1] == p);
			}

			(group ? bot : top).appendChild(E('li', {}, E('a', {
				'class': `u-rail-i${active ? ' active' : ''}`,
				'href': href,
				'data-label': label,
				'aria-label': label,
				'aria-current': active ? 'page' : null
			}, [ icon(ic) ])));
		});
	},

	renderSettingsNav(groups, path, native) {
		const list = byId('u-snav-list');
		const query = byId('u-snav-q');
		const cur = (p) => (p.key == path[1] && path.length <= 3) || p.key == `${path[1]}/${path[2]}` || p.key == path.slice(1, 4).join('/');
		let current = null;

		if (!list)
			return;

		const draw = (q) => {
			const nodes = [];

			q = (q || '').trim().toLowerCase();

			if (native.length && path[1] == 'settings')
				return list.replaceChildren(...this.nativeNav(groups, native, cur, q, (c) => current = current || c));

			groups.forEach((g) => {
				const hit = (p) => !q || g.title.toLowerCase().indexOf(q) >= 0 || p.title.toLowerCase().indexOf(q) >= 0;
				const shown = g.pages.filter(hit);
				const isCur = g.pages.some(cur);

				if (!shown.length)
					return;

				if (isCur && !current)
					current = { group: g, page: g.pages.filter(cur)[0] };

				const subs = (q || isCur) && g.pages.length > 1;

				nodes.push(E('li', {}, [
					E('a', {
						'class': `u-snav-i${isCur ? ' active' : ''}`,
						'href': shown[0].url
					}, [ icon(g.icon), E('span', {}, [ g.title ]) ]),
					subs ? E('ul', { 'class': 'u-snav-sub' }, shown.map((p) => E('li', {}, E('a', {
						'class': cur(p) ? 'active' : null,
						'href': p.url
					}, [ icon(subIcon(p, g.icon)), E('span', {}, [ p.title ]) ])))) : ''
				]));

				if (SEP_AFTER[g.name] && !q)
					nodes.push(E('li', { 'class': 'u-snav-sep', 'role': 'separator' }));
			});

			list.replaceChildren(...nodes);
		};

		draw('');
		query?.addEventListener('input', () => draw(query.value));

		/* Phone (10.6 web at 412 px): no bar above the page; a 48 px menu
		   button in the content's top-left corner opens the navigation as
		   a sheet over the page. */
		const main = byId('maincontent');

		if (main) {
			const crumbs = current ? [ current.group.title ].concat(current.page && current.group.pages.length > 1 ? [ current.page.title ] : []) : [];

			main.insertBefore(E('button', {
				'type': 'button',
				'class': 'u-setbar',
				'aria-label': crumbs.length ? `${_('Settings')} › ${crumbs.join(' › ')}` : _('Settings'),
				'click': () => document.body.classList.add('u-side-open')
			}, [ icon('menu') ]), main.firstChild);
		}

		list.addEventListener('click', (ev) => {
			if (ev.target.closest('a'))
				document.body.classList.remove('u-side-open');
		});
	},

	/* Native pages in their 11.1 sections, then "Advanced (LuCI)" holding
	   the grouped LuCI pages. */
	nativeNav(groups, native, cur, q, setCur) {
		const hit = (t) => !q || t.toLowerCase().indexOf(q) >= 0;
		const nodes = [];
		const advCur = groups.some((g) => g.pages.some(cur));
		const sections = [ [], [], [], [] ];
		const sep = () => E('li', { 'class': 'u-snav-sep', 'role': 'separator' });
		const row = (p, name, crumb) => {
			const c = cur(p);

			if (c)
				setCur({ group: crumb, page: p });

			return E('li', {}, E('a', { 'class': `u-snav-i${c ? ' active' : ''}`, 'href': p.url, 'aria-current': c ? 'page' : null },
				[ icon(NATIVE_ICON[name] || 'settings'), E('span', {}, [ p.title ]) ]));
		};

		native.forEach((p) => {
			const name = p.key.split('/')[1];

			sections[NATIVE_SECTION[name] ?? 1].push(Object.assign({ name }, p));
		});

		sections.forEach((sec, i) => {
			const items = [];

			sec.forEach((p) => {
				const kids = (p.kids || []).filter((k) => hit(k.title) || hit(p.title));

				if (p.kids && i == 3)
					return kids.forEach((k) => items.push(row(k, k.name, { title: k.title, pages: [ k ] })));

				if (!p.kids)
					return (hit(p.title) || (p.name == 'protection' && hit(_('Ad Blocking'))) ||
						(p.name == 'profiles' && hit(_('Profiles')))) ? items.push(row(p, p.name, { title: p.title, pages: [ p ] })) : null;

				if (!kids.length)
					return;

				/* a collapsible parent (Policy Engine); searching or one of
				   its pages being open shows its pages */
				const id = `u-snav-${p.name}`;
				let shut = !q && !p.kids.some(cur) && store(`easywrt.snav.${p.name}`) == '1';
				const sub = E('ul', { 'class': 'u-snav-kids', 'id': id, 'hidden': shut ? '' : null },
					kids.map((k) => row(k, k.name, { title: p.title, pages: p.kids })));
				const btn = E('button', { 'type': 'button', 'class': 'u-snav-i u-snav-par', 'aria-expanded': String(!shut), 'aria-controls': id, 'click': () => {
					shut = !shut;
					sub.hidden = shut;
					btn.setAttribute('aria-expanded', String(!shut));
					store(`easywrt.snav.${p.name}`, shut ? '1' : '');
				} }, [ icon(NATIVE_ICON[p.name] || 'list'), E('span', {}, [ p.title ]), icon('chevron-up', 'cx-icon u-snav-chev') ]);

				items.push(E('li', {}, [ btn, sub ]));
			});

			if (!items.length)
				return;

			if (nodes.length)
				nodes.push(sep());

			if (i == 3)
				nodes.push(E('li', { 'class': 'u-snav-cap' }, [ document.querySelector('.u-appname')?.title || _('Router') ]));

			nodes.push(...items);
		});

		return nodes;
	},

	/* Third menu level and deeper: capsule tabs above the page. */
	/* Walks the raw tree: getChildren() swaps an alias node's children for
	   its target's, which would hide e.g. System Log | Kernel Log. */
	renderTabs(tree, path) {
		let node = tree;

		for (let i = 0; node && i < 3; i++)
			node = node.children?.[path[i]];

		/* native settings sections list their pages in the settings navigation;
		   LG01: the Cortex Logs page has no tab strip (10.6), its System Log
		   and Kernel Log stay reachable from the page's advanced links */
		const events = path[1] == 'status' && path[2] == 'logs' && path[3] == 'events';

		if (node && path.length >= 3 && path[1] != 'settings' && !events)
			this.renderTabMenu(node, path.slice(0, 3).join('/'), 0);
	},

	renderTabMenu(node, url, level) {
		const container = byId('tabmenu');
		const children = ui.menu.getChildren(node);
		const ul = E('ul', { 'class': 'tabs' });
		let activeNode = null;

		if (!container)
			return;

		children.forEach((child) => {
			const isActive = (L.env.dispatchpath[3 + level] == child.name);

			ul.appendChild(E('li', { 'class': `tabmenu-item-${child.name}${isActive ? ' active' : ''}` }, [
				E('a', { 'href': L.url(...url.split('/'), child.name) }, [ _(child.title) ])
			]));

			if (isActive)
				activeNode = child;
		});

		if (!ul.children.length)
			return;

		container.appendChild(ul);
		container.style.display = '';

		if (activeNode)
			this.renderTabMenu(activeNode, `${url}/${activeNode.name}`, level + 1);
	}
});
