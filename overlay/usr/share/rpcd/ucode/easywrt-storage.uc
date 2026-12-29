'use strict';
import { lsdir, readfile, realpath, popen } from 'fs';
import { storage } from 'cortex.storage';
import { preparation } from 'cortex.prepare';
const service = '/etc/init.d/easywrt-cloud';
function select(action, args) {
	let result = storage(action, args);
	if (result.ok && action == 'connect') {
		if (system([service, 'start']) != 0) {
			storage('cloudDisconnect');
			return { error: 'service' };
		}
	} else if (result.ok && result.stopped) system([service, 'stop']);
	return result;
}
function rtrim(s) {
	return s == null ? '' : replace(s, /\s+$/, '');
}
function rd(p) {
	return rtrim(readfile(p));
}
function usbClassLabel(code) {
	if (code == '08') return 'Storage';
	if (code == '02' || code == '0a' || code == 'e0') return 'Network';
	if (code == '01') return 'Audio';
	if (code == '03') return 'HID';
	if (code == '07') return 'Printer';
	if (code == '09') return 'Hub';
	if (code == '0e') return 'Video';
	if (code == 'ff') return 'Vendor';
	return 'USB Device';
}
function speedLabel(mbps) {
	let s = +mbps;
	if (!s || s <= 0) return '';
	if (s >= 10000) return sprintf('USB 3.2 · %d Gbps', s / 1000);
	if (s >= 5000) return 'USB 3.0 · 5 Gbps';
	if (s >= 480) return 'USB 2.0 · 480 Mbps';
	if (s >= 12) return 'USB 1.1 · 12 Mbps';
	return sprintf('USB 1.0 · %s Mbps', mbps);
}
function usbDevices() {
	let mounts = {};
	let mp = readfile('/proc/mounts') || '';
	for (let line in split(mp, '\n')) {
		let p = split(line, ' ');
		if (length(p) >= 3 && substr(p[0], 0, 5) == '/dev/') {
			let dev = p[0];
			if (!mounts[dev]) mounts[dev] = [];
			push(mounts[dev], { device: dev, mountpoint: p[1], fstype: p[2], total_bytes: 0, used_bytes: 0, free_bytes: 0, used_pct: 0 });
		}
	}
	let dfp = popen('df -k 2>/dev/null', 'r');
	let dfByMnt = {};
	if (dfp) {
		let dftext = dfp.read('all') || '';
		dfp.close();
		for (let line in split(dftext, '\n')) {
			let parts = filter(split(rtrim(line), /[ \t]+/), x => x != '');
			if (length(parts) >= 6 && substr(parts[0], 0, 5) == '/dev/') {
				let total = (+parts[1] || 0) * 1024;
				let used = (+parts[2] || 0) * 1024;
				let avail = (+parts[3] || 0) * 1024;
				let pct = total > 0 ? int((used * 100) / total) : 0;
				dfByMnt[parts[5]] = { total_bytes: total, used_bytes: used, free_bytes: avail, used_pct: pct };
			}
		}
	}
	let blocks = [];
	for (let b in (lsdir('/sys/block') || [])) {
		if (!match(b, /^(sd|mmcblk|nvme)/)) continue;
		let rp = realpath('/sys/block/' + b) || '';
		let sectors = +(rd('/sys/block/' + b + '/size') || '0');
		let sizeBytes = sectors * 512;
		let statParts = filter(split(rd('/sys/block/' + b + '/stat'), /[ \t]+/), x => x != '');
		let readBytes = length(statParts) > 2 ? (+statParts[2] || 0) * 512 : 0;
		let writtenBytes = length(statParts) > 6 ? (+statParts[6] || 0) * 512 : 0;
		let model = rd('/sys/block/' + b + '/device/model');
		let devMounts = [];
		for (let dname, mlist in mounts) {
			if (dname == '/dev/' + b || substr(dname, 0, length('/dev/' + b)) == '/dev/' + b) {
				for (let m in mlist) {
					let df = dfByMnt[m.mountpoint];
					if (df) {
						m.total_bytes = df.total_bytes;
						m.used_bytes = df.used_bytes;
						m.free_bytes = df.free_bytes;
						m.used_pct = df.used_pct;
					}
					push(devMounts, m);
				}
			}
		}
		push(blocks, {
			name: b, path: rp, model, size_bytes: sizeBytes,
			read_bytes: readBytes, written_bytes: writtenBytes, mounts: devMounts
		});
	}
	let out = [];
	for (let entry in (lsdir('/sys/bus/usb/devices') || [])) {
		if (substr(entry, 0, 3) == 'usb' || index(entry, ':') >= 0) continue;
		let base = '/sys/bus/usb/devices/' + entry;
		let vid = rd(base + '/idVendor');
		let pid = rd(base + '/idProduct');
		if (!vid || !pid) continue;
		let vendor = rd(base + '/manufacturer');
		let product = rd(base + '/product');
		let serial = rd(base + '/serial');
		let speed = rd(base + '/speed');
		let maxPower = rd(base + '/bMaxPower');
		let version = rd(base + '/version');
		let cls = lc(rd(base + '/bDeviceClass') || '');
		let ifCls = '';
		for (let sub in (lsdir(base) || [])) {
			if (index(sub, entry + ':') == 0) {
				let c = lc(rd(base + '/' + sub + '/bInterfaceClass') || '');
				if (c && c != '00') { ifCls = c; break; }
			}
		}
		let effCls = (cls && cls != '00' && cls != 'ef') ? cls : ifCls;
		let className = usbClassLabel(effCls);
		let matchedBlocks = filter(blocks, b => index(b.path, '/' + entry + '/') >= 0);
		let totalBytes = 0, usedBytes = 0, freeBytes = 0, readBytes = 0, writtenBytes = 0;
		let blockName = '';
		let devMounts = [];
		for (let mb in matchedBlocks) {
			if (!blockName) blockName = mb.name;
			totalBytes += mb.size_bytes;
			readBytes += mb.read_bytes;
			writtenBytes += mb.written_bytes;
			for (let m in mb.mounts) {
				usedBytes += m.used_bytes;
				freeBytes += m.free_bytes;
				push(devMounts, m);
			}
		}
		let usedPct = totalBytes > 0 && usedBytes > 0 ? int((usedBytes * 100) / totalBytes) : 0;
		if (length(matchedBlocks) > 0 && className == 'USB Device') className = 'Storage';
		let name = trim((vendor ? vendor + ' ' : '') + (product || ''));
		if (!name) name = length(matchedBlocks) > 0 ? (matchedBlocks[0].model || 'USB Storage') : ('USB ' + vid + ':' + pid);
		push(out, {
			id: entry,
			name,
			vendor,
			product,
			serial,
			vid,
			pid,
			class_name: className,
			speed_mbps: +speed || 0,
			speed_label: speedLabel(speed),
			max_power: maxPower,
			version: trim(version),
			block: blockName,
			size_bytes: totalBytes,
			used_bytes: usedBytes,
			free_bytes: freeBytes,
			used_pct: usedPct,
			read_bytes: readBytes,
			written_bytes: writtenBytes,
			mounts: devMounts
		});
	}
	return { devices: out };
}
return { 'easywrt.storage': {
	cloudStatus: { call: () => storage('cloudStatus') },
	cloudScope: { args: { scope: '' }, call: req => storage('cloudScope', req.args.scope) },
	connect: { args: { origin: '', token: '', scope: '' }, call: req => select('connect', req.args) },
	cloudDisconnect: { call: () => select('cloudDisconnect') },
	history: { args: { days: 0 }, call: req => storage('history', { days: req.args.days }) },
	usbOptions: { call: () => preparation() },
	usbDevices: { call: () => usbDevices() },
	status: { call: () => storage('status') },
	checkpoint: { call: () => storage('checkpoint') },
	save: { args: { mode: '' }, call: req => select('save', req.args.mode) },
	usbApply: { args: { token: '', id: '' }, call: req => select('usbApply', req.args) },
	attach: { args: { token: '', approved: false }, call: req => (req.args.approved === true || req.args.approved === 1) ? storage('attach', req.args.token) : { error: 'approval' } },
	disconnect: { args: { token: '' }, call: req => storage('disconnect', req.args.token) },
	download: { call: () => storage('export') }
} };
