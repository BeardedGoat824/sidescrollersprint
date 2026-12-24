// Draws every picture in the game. To change the look, edit this file and run:
//     node carnival.js <output folder>
// It needs Playwright. It writes PNGs; save them as .webp in ../app/src/main/res/drawable-nodpi/.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const FONT = fs.readFileSync(path.join(__dirname, '../app/src/main/res/font/rye.ttf')).toString('base64');

const INK = '#0d0408', BLOOD = '#a30f22', RED = '#d3182f', BONE = '#f0e0c0', GOLD = '#ffc247', POISON = '#a8ff3e';

/** The same "random" numbers every time, so the pictures only change when this file does. */
function dice(seed) {
    return (low, high) => {
        seed = (seed * 16807) % 2147483647;
        return low + (high - low) * seed / 2147483647;
    };
}
const times = (n, f) => [...Array(n).keys()].map(f).join('');
const bulb = (x, y, r = 2.2, colour = GOLD) =>
    `<circle cx="${x}" cy="${y}" r="${r * 2.6}" fill="${colour}" opacity=".22"/><circle cx="${x}" cy="${y}" r="${r}" fill="${colour}"/><circle cx="${x - r * 0.2}" cy="${y - r * 0.2}" r="${r * 0.45}" fill="#fff6d8"/>`;

// ---- Sky and moon ----

function sky() {
    const r = dice(77);
    const bat = (x, y, s) => `<path transform="translate(${x} ${y}) scale(${s})" fill="${INK}" d="M0,2 C-3,-3 -5,-5 -5,-9 L-2,-6 L2,-6 L5,-9 C5,-5 3,-3 0,2 M-3,-3 C-10,-13 -22,-13 -31,-8 C-25,-7 -23,-3 -23,1 C-18,-3 -14,-1 -12,3 C-9,-1 -5,0 0,6 C5,0 9,-1 12,3 C14,-1 18,-3 23,1 C23,-3 25,-7 31,-8 C22,-13 10,-13 3,-3 Z"/>`;
    return `<defs>
      <linearGradient id="night" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#040206"/><stop offset=".45" stop-color="#14060f"/><stop offset=".78" stop-color="#3a0a16"/><stop offset="1" stop-color="#7d1719"/></linearGradient>
      <filter id="smoke" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".0028 .009" numOctaves="5" seed="8"/><feColorMatrix values="0 0 0 0 .62  0 0 0 0 .08  0 0 0 0 .13  2.6 0 0 0 -1.22"/></filter>
      <filter id="dark" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".003 .012" numOctaves="4" seed="21"/><feColorMatrix values="0 0 0 0 .02  0 0 0 0 .01  0 0 0 0 .02  0 3 0 0 -1.35"/></filter>
    </defs>
    <rect width="1024" height="1024" fill="url(#night)"/>
    ${times(110, () => `<circle cx="${r(0, 1024)}" cy="${r(0, 640)}" r="${r(0.5, 1.6)}" fill="${BONE}" opacity="${r(0.2, 0.75)}"/>`)}
    <rect width="1024" height="1024" filter="url(#smoke)" opacity=".55"/><rect width="1024" height="1024" filter="url(#dark)" opacity=".75"/>
    ${bat(330, 560, 0.75)}${bat(385, 600, 0.5)}${bat(290, 640, 0.42)}${bat(560, 500, 0.45)}`;
}

function moon() { // 300 x 300
    const tooth = i => { // along a grin from (62,176) to (238,176)
        const at = t => [62 + 176 * t, 176 + 62 * Math.sin(Math.PI * t)];
        const a = at(i / 11), b = at((i + 1) / 11), m = at((i + 0.5) / 11);
        return `<path d="M${a} L${m[0]},${m[1] - 17 * Math.sin(Math.PI * (i + 0.5) / 11) - 3} L${b} Z" fill="#fff3cf"/>` +
            `<path d="M${a[0]},${a[1] - 34 * Math.sin(Math.PI * i / 11)} L${m[0]},${m[1] - 15 * Math.sin(Math.PI * (i + 0.5) / 11)} L${b[0]},${b[1] - 34 * Math.sin(Math.PI * (i + 1) / 11)} Z" fill="#fff3cf"/>`;
    };
    const eye = flip => `<g transform="translate(150 118) scale(${flip} 1)">
        <path d="M22,-4 C34,-34 66,-40 88,-26 C84,2 50,20 22,-4 Z" fill="#2a0508"/>
        <circle cx="54" cy="-10" r="9" fill="${RED}"/><circle cx="54" cy="-10" r="4" fill="#ffe9a8"/></g>`;
    return `<defs>
      <radialGradient id="face" cx=".38" cy=".32" r=".8"><stop offset="0" stop-color="#ffe9b4"/><stop offset=".55" stop-color="#f0a75c"/><stop offset="1" stop-color="#a22a22"/></radialGradient>
      <filter id="stone"><feTurbulence type="fractalNoise" baseFrequency=".022" numOctaves="4" seed="4"/><feColorMatrix values="0 0 0 0 .35  0 0 0 0 .06  0 0 0 0 .06  1.9 0 0 0 -.85"/><feComposite in2="SourceGraphic" operator="in"/></filter>
    </defs>
    <circle cx="150" cy="150" r="140" fill="url(#face)"/><circle cx="150" cy="150" r="140" filter="url(#stone)" opacity=".75"/>
    ${[[64, 92, 13], [226, 66, 10], [150, 40, 15], [246, 140, 9], [44, 150, 8], [196, 252, 11], [104, 262, 9]].map(([x, y, s]) => `<circle cx="${x}" cy="${y}" r="${s}" fill="#7c2018" opacity=".35"/><path d="M${x - s},${y} A${s},${s} 0 0 0 ${x + s},${y}" fill="none" stroke="#ffe2a0" stroke-width="1.5" opacity=".45"/>`).join('')}
    ${eye(1)}${eye(-1)}
    <path d="M150,132 L141,158 L159,158 Z" fill="#2a0508"/>
    <path d="M52,166 C96,190 204,190 248,166 C240,236 196,256 150,256 C104,256 60,236 52,166 Z" fill="#2a0508" transform="translate(0 -8)"/>
    ${times(11, tooth)}`;
}

// ---- The fairground ----

function tent(x, base, w, h, a, b, seed, flag = true) {
    const top = base - h, eave = base - h * 0.42, half = w / 2, n = 8;
    const edge = (i, y, spread) => [x + (i / n - 0.5) * w * spread, y];
    let s = '';
    for (let i = 0; i < n; i++) {
        const [l] = edge(i, 0, 1), [r2] = edge(i + 1, 0, 1), [lb] = edge(i, 0, 0.9), [rb] = edge(i + 1, 0, 0.9);
        const colour = i % 2 ? b : a;
        s += `<path d="M${x},${top} Q${x + (l - x) * 0.32},${eave - (eave - top) * 0.36} ${l},${eave} L${r2},${eave} Q${x + (r2 - x) * 0.32},${eave - (eave - top) * 0.36} ${x},${top} Z" fill="${colour}"/>`;
        s += `<path d="M${lb},${eave} L${rb},${eave} L${rb},${base} L${lb},${base} Z" fill="${i % 2 ? a : b}"/>`;
    }
    s += `<path d="M${x - half * 0.9},${eave} H${x + half * 0.9} V${base} H${x - half * 0.9} Z" fill="url(#shade)"/>`;
    s += `<path d="M${x},${top} Q${x + half * 0.32},${eave - (eave - top) * 0.36} ${x + half},${eave} L${x + half * 0.1},${eave} Z" fill="${INK}" opacity=".38"/>`;
    for (let i = 0; i < n; i++) {
        const [l] = edge(i, 0, 1), [r2] = edge(i + 1, 0, 1);
        s += `<path d="M${l},${eave - 1} L${r2},${eave - 1} Q${(l + r2) / 2},${eave + w / n * 0.95} ${l},${eave - 1} Z" fill="${i % 2 ? a : b}" stroke="${INK}" stroke-width=".8"/>`;
    }
    const dw = w * 0.11, dh = h * 0.33; // the way in, lit from inside
    s += `<path d="M${x},${base - dh * 1.05} C${x - dw * 0.6},${base - dh * 0.6} ${x - dw},${base - dh * 0.3} ${x - dw * 1.2},${base} H${x + dw * 1.2} C${x + dw},${base - dh * 0.3} ${x + dw * 0.6},${base - dh * 0.6} ${x},${base - dh * 1.05} Z" fill="url(#inside)" stroke="${INK}" stroke-width="1.2"/>`;
    s += times(n + 1, i => bulb(edge(i, 0, 1)[0], eave, 1.5));
    if (flag) s += `<path d="M${x},${top + 1} V${top - 13}" stroke="${INK}" stroke-width="1.6"/><path d="M${x},${top - 13} L${x + 15},${top - 9} L${x},${top - 5} Z" fill="${RED}"/>`;
    return s;
}

function wheel(x, y, r, colour, light) {
    const at = (i, n, q) => [x + Math.cos(i / n * 2 * Math.PI) * q, y + Math.sin(i / n * 2 * Math.PI) * q];
    return `<g stroke="${colour}" fill="none"><circle cx="${x}" cy="${y}" r="${r}" stroke-width="3.5"/><circle cx="${x}" cy="${y}" r="${r * 0.86}" stroke-width="1.8"/><circle cx="${x}" cy="${y}" r="${r * 0.3}" stroke-width="1.8"/>
      ${times(12, i => `<path d="M${x},${y} L${at(i, 12, r)}" stroke-width="1.8"/>`)}
      <path d="M${x},${y} L${x - r * 0.55},${y + r * 1.5} M${x},${y} L${x + r * 0.55},${y + r * 1.5}" stroke-width="5"/></g>
      ${times(12, i => { const [cx, cy] = at(i, 12, r); return `<path d="M${cx - 7},${cy + 3} H${cx + 7} L${cx + 5},${cy + 13} H${cx - 5} Z M${cx - 8},${cy + 1} Q${cx},${cy - 8} ${cx + 8},${cy + 1} Z" fill="${colour}"/>`; })}
      ${times(24, i => bulb(...at(i + 0.5, 24, r), 1.5, light))}`;
}

const FAIR = `<defs>
  <linearGradient id="shade" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${INK}" stop-opacity=".65"/><stop offset="1" stop-color="${INK}" stop-opacity=".25"/></linearGradient>
  <linearGradient id="inside" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ff7a1a"/><stop offset="1" stop-color="#ffe08a"/></linearGradient></defs>`;

function farFair() { // 1440 x 260, repeats sideways
    const dark = '#22070f', H = 260;
    const rail = x => H - 60 - 62 * Math.sin(x / 720 * 2 * Math.PI) - 34 * Math.sin(x / 360 * 2 * Math.PI + 1);
    const track = [...Array(181).keys()].map(i => [i * 8, rail(i * 8)]);
    return FAIR + `<g opacity=".95">
      <polyline points="${track.join(' ')}" fill="none" stroke="${dark}" stroke-width="4"/><polyline points="${track.map(([x, y]) => [x, y + 8]).join(' ')}" fill="none" stroke="${dark}" stroke-width="2"/>
      <path d="${track.filter((_, i) => i % 3 === 0).map(([x, y], i) => `M${x},${y} V${H} M${x},${y + 14} l24,40`).join(' ')}" stroke="${dark}" stroke-width="1.8" fill="none"/></g>
      ${wheel(330, 112, 98, '#2b0913', '#ff8a3c')}${wheel(1080, 138, 74, '#2b0913', '#ff5a4a')}
      <path d="M690,${H} V70 L700,40 L710,70 V${H} Z M682,${H} h36 v-26 h-36 Z M686,78 h28 v10 h-28 Z" fill="#2b0913"/>${bulb(700, 38, 3, '#ff5a4a')}
      ${times(9, i => bulb(700, 96 + i * 15, 1.3, '#ff8a3c'))}
      <rect y="${H - 14}" width="1440" height="14" fill="${dark}"/>`;
}

function nearFair() { // 1152 x 176, repeats sideways
    const H = 176, b = '#cdb48c', r = '#8e1220', p = '#3d1238';
    const string = (x1, y1, x2, y2, n) => {
        const at = t => [x1 + (x2 - x1) * t, y1 + (y2 - y1) * t + 26 * Math.sin(Math.PI * t)];
        const colours = [GOLD, '#ff5a4a', POISON];
        return `<path d="M${x1},${y1} Q${(x1 + x2) / 2},${(y1 + y2) / 2 + 52} ${x2},${y2}" stroke="${INK}" stroke-width="1.3" fill="none"/>` + times(n - 1, i => bulb(...at((i + 1) / n), 1.8, colours[i % 3]));
    };
    const post = x => `<path d="M${x},${H} V62" stroke="${INK}" stroke-width="4"/>${bulb(x, 60, 3)}`;
    const booth = x => `<path d="M${x},${H} V${H - 62} H${x + 54} V${H} Z" fill="#2a0c14"/>${times(6, i => `<path d="M${x - 6 + i * 11},${H - 74} h11 v12 q-5.5,9 -11,0 Z" fill="${i % 2 ? b : r}"/>`)}
      <rect x="${x + 10}" y="${H - 54}" width="34" height="20" fill="url(#inside)"/><path d="M${x + 27},${H - 51} c-6,0 -8,4 -8,9 l3,3 v5 h10 v-5 l3,-3 c0,-5 -2,-9 -8,-9" fill="${INK}"/>
      <text x="${x + 27}" y="${H - 21}" font-family="Rye" font-size="9" text-anchor="middle" fill="${GOLD}">TICKETS</text>`;
    const fence = times(144, i => `<path d="M${i * 8 + 1},${H} v-15 l2.5,-5 l2.5,5 v15 Z" fill="#1a0810"/>`) + `<rect y="${H - 10}" width="1152" height="2.5" fill="#1a0810"/>`;
    return FAIR + tent(470, H, 150, 104, p, b, 3) + tent(1010, H, 170, 112, p, b, 4) +
        tent(196, H, 290, 160, r, b, 1) + tent(760, H, 236, 138, r, b, 2) +
        booth(384) + booth(900) + string(560, 62, 640, 72, 5) + string(350, 90, 560, 62, 9) + string(1080, 66, 1150, 74, 5) + string(880, 74, 1080, 66, 9) +
        post(560) + post(1080) + fence;
}

function stage() { // 960 x 229, repeats sideways
    const r = dice(5), w = 48;
    return `<defs><linearGradient id="fall" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#050205" stop-opacity="0"/><stop offset=".45" stop-color="#050205" stop-opacity=".35"/><stop offset="1" stop-color="#050205"/></linearGradient>
      <linearGradient id="cloth" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity=".5"/><stop offset=".35" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".45"/></linearGradient>
      <linearGradient id="brass" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffdf8a"/><stop offset=".5" stop-color="#c27a1c"/><stop offset="1" stop-color="#5a2c0a"/></linearGradient></defs>
    <rect width="960" height="229" fill="#1b0b0c"/>
    ${times(24, i => `<rect x="${i * 40}" y="16" width="38.5" height="213" fill="hsl(${r(4, 14)} 38% ${r(8, 12.5)}%)"/><path d="M${i * 40 + r(8, 30)},60 q${r(-6, 6)},70 ${r(-3, 3)},169" stroke="#000" stroke-width="1.2" opacity=".45" fill="none"/><circle cx="${i * 40 + 8}" cy="136" r="1.8" fill="#000"/><circle cx="${i * 40 + 30}" cy="136" r="1.8" fill="#000"/>`)}
    ${[[150, 'NO', 'EXIT'], [470, 'FREAK', 'SHOW'], [790, 'LAST', 'RIDE']].map(([x, a, b], i) => `<g transform="translate(${x} 95) rotate(${[-4, 3, -2][i]})"><rect x="-44" y="-30" width="88" height="62" fill="#b99b6b"/><rect x="-39" y="-25" width="78" height="52" fill="none" stroke="#5a1015" stroke-width="2"/><text text-anchor="middle" font-family="Rye" font-size="21" fill="#5a1015"><tspan x="0" y="-2">${a}</tspan><tspan x="0" y="20">${b}</tspan></text></g>`).join('')}
    ${times(20, i => `<path d="M${i * w},16 h${w} v18 q${-w / 2},44 ${-w},0 Z" fill="${i % 2 ? '#d8c39c' : '#a11124'}" stroke="${INK}" stroke-width="2"/><path d="M${i * w},16 h${w} v18 q${-w / 2},44 ${-w},0 Z" fill="url(#cloth)"/>`)}
    <rect width="960" height="17" fill="url(#brass)"/><rect width="960" height="2.5" fill="#fff1c0"/><rect y="16" width="960" height="2" fill="${INK}"/>
    ${times(40, i => bulb(i * 24 + 12, 9.5, 3, i % 2 ? GOLD : '#ff6a3c'))}
    <rect y="18" width="960" height="211" fill="url(#fall)"/>`;
}

// ---- Things to jump over ----

const harlequin = (x, y, w, h, nx, ny) => {
    const dx = w / nx, dy = h / ny;
    return `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#7a0d1c"/>` + times(nx * ny, k => {
        const cx = x + (k % nx + 0.5) * dx, cy = y + (Math.floor(k / nx) + 0.5) * dy;
        return `<path d="M${cx},${cy - dy / 2} L${cx + dx / 2},${cy} L${cx},${cy + dy / 2} L${cx - dx / 2},${cy} Z" fill="${BONE}"/>`;
    });
};
const frame = (x, y, w, h) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="1.5" fill="none" stroke="#e0a030" stroke-width="3"/><rect x="${x - 1.2}" y="${y - 1.2}" width="${w + 2.4}" height="${h + 2.4}" rx="2" fill="none" stroke="${INK}" stroke-width="1"/>`;

const mimic = () => // 40 x 52: a box with something in it
    `<rect x="1" y="17" width="38" height="13" fill="${INK}"/>
     <ellipse cx="13" cy="21.5" rx="4.4" ry="3.6" fill="${POISON}"/><ellipse cx="27" cy="21.5" rx="4.4" ry="3.6" fill="${POISON}"/><path d="M13.6,18 v7 M26.4,18 v7" stroke="${INK}" stroke-width="2"/>
     <path d="M7,17 L18,20.5 M33,17 L22,20.5" stroke="${INK}" stroke-width="3"/>
     ${harlequin(2.5, 31, 35, 18.5, 3, 1)}${frame(2.5, 31, 35, 18.5)}
     <path d="M3,31 ${times(7, i => `l2.43,-6 l2.43,6 `)}Z" fill="#fff6dc" stroke="${INK}" stroke-width=".6"/>
     <g transform="rotate(-7 20 10)"><rect x="1.5" y="5" width="37" height="9.5" rx="2" fill="${RED}" stroke="${INK}" stroke-width="1"/><path d="M1.5,12 h37" stroke="#e0a030" stroke-width="3"/><circle cx="20" cy="4.6" r="3.4" fill="#e0a030" stroke="${INK}" stroke-width="1"/></g>`;

const jack = () => // 40 x 78: the clown is out
    `<path d="M20,3 L31,24 H9 Z" fill="${BLOOD}" stroke="${INK}" stroke-width="1.2" stroke-linejoin="round"/><path d="M16.4,10 L26.6,16 M12.6,17 L29,23" stroke="${BONE}" stroke-width="2.4"/><circle cx="20" cy="4" r="3.4" fill="${GOLD}" stroke="${INK}" stroke-width="1"/>
     <path d="M10,22 C3,18 0,24 2,28 C-1,31 1,37 6,37 C8,40 12,38 12,36 Z M30,22 C37,18 40,24 38,28 C41,31 39,37 34,37 C32,40 28,38 28,36 Z" fill="#ff5a1a" stroke="${INK}" stroke-width="1.2" stroke-linejoin="round"/>
     <path d="M8,30 C8,20 32,20 32,30 C32,42 26,47 20,47 C14,47 8,42 8,30 Z" fill="#fbf3e2" stroke="${INK}" stroke-width="1.2"/>
     <path d="M14.5,22.5 L18,28.5 L14.5,35 L11,28.5 Z M25.5,22.5 L29,28.5 L25.5,35 L22,28.5 Z" fill="${INK}"/><circle cx="14.6" cy="28.6" r="2.1" fill="${RED}"/><circle cx="25.4" cy="28.6" r="2.1" fill="${RED}"/><circle cx="14.6" cy="28.6" r=".8" fill="#fff"/><circle cx="25.4" cy="28.6" r=".8" fill="#fff"/>
     <circle cx="20" cy="32.6" r="2.7" fill="${RED}" stroke="${INK}" stroke-width=".7"/>
     <path d="M10.5,34.5 C15,39 25,39 29.5,34.5 C28,43 24,45 20,45 C16,45 12,43 10.5,34.5 Z" fill="#6a0914" stroke="${INK}" stroke-width=".8"/><path d="M12.5,37 l2,3 l1.8,-2 l1.8,3 l1.9,-2.6 l1.9,2.6 l1.8,-3 l1.8,2 l2,-3 C24,39.4 16,39.4 12.5,37 Z" fill="#fffbe8"/>
     <path d="M7,49 L11,44.5 L15,48 L20,44.5 L25,48 L29,44.5 L33,49 L29,53 L11,53 Z" fill="${GOLD}" stroke="${INK}" stroke-width="1"/>
     ${harlequin(2.5, 54, 35, 21.5, 3, 1)}${frame(2.5, 54, 35, 21.5)}`;

// ---- The goat ----

const W = 150, H = 170, FLOOR = 167;

// Thigh and knee angle of one leg through a stride, in degrees. Forward is positive.
const STRIDE = [[32, 12], [18, 34], [-4, 26], [-30, 14], [-30, 62], [2, 104], [38, 96], [48, 44]];
const LIFT = [3, 0, 0, 5, 3, 0, 0, 5]; // how far the lower foot is off the ground

const rad = d => d * Math.PI / 180;
const go = ([x, y], angle, length) => [x + Math.sin(rad(angle)) * length, y + Math.cos(rad(angle)) * length];
const pt = ([x, y]) => `${x.toFixed(1)},${y.toFixed(1)}`;
const line = (points, width, colour) => `<polyline points="${points.map(pt).join(' ')}" fill="none" stroke="${colour}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round"/>`;
const limb = (points, width, colour) => line(points, width + 5, INK) + line(points, width, colour);

function legPoints(hip, thigh, knee) {
    const k = go(hip, thigh, 23);
    return { k, a: go(k, thigh - knee, 24), angle: thigh - knee };
}

function leg(hip, [thigh, knee], near) {
    const { k, a, angle } = legPoints(hip, thigh, knee);
    const cuff = go(k, angle, 9), pale = near ? BONE : '#a8987f', side = (q, along) => go(q, along + 90, 2.6);
    const tilt = Math.max(-70, Math.min(25, angle * 0.9));
    return limb([k, a], 7, pale) + limb([hip, k, cuff], 12, near ? '#241c2c' : '#17111d') +
        line([side(hip, thigh), side(k, (thigh + angle) / 2), side(cuff, angle)], 2.6, near ? BONE : '#85765f') +
        `<g transform="translate(${pt(a)}) rotate(${-tilt})"><path d="M-6,-3 L6,-3 L12,8 L2,8 L1,4 L-1,8 L-7,8 Z" fill="${near ? '#4a2a2a' : '#2f1a1c'}" stroke="${INK}" stroke-width="2.5" stroke-linejoin="round"/></g>`;
}

function arm(shoulder, upper, bend, near) {
    const e = go(shoulder, upper, 17), h = go(e, upper + bend, 15), cuff = go(e, upper + bend, 9);
    return limb([e, h], 6, near ? '#fff6e0' : '#b5a68c') + limb([shoulder, e, go(e, upper + bend, 6)], 11, near ? RED : '#7a0d1c') +
        line([go(cuff, upper + bend + 90, 4.5), go(cuff, upper + bend - 90, 4.5)], 3, near ? GOLD : '#9a6c20') +
        `<circle cx="${h[0]}" cy="${h[1]}" r="5" fill="${near ? '#fff6e0' : '#b5a68c'}" stroke="${INK}" stroke-width="2"/>`;
}

// Drawn around the middle of the skull. `wind` blows the beard back.
const head = (wind, tilt) => `<g transform="rotate(${tilt})">
  <path d="M-8,-15 C-22,-30 -42,-30 -50,-12 C-51,-5 -46,-3 -44,-8 C-37,-19 -26,-17 -19,-6 Z" fill="#3b2a30" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M8,12 C${10 - wind},26 ${2 - wind},34 ${-10 - wind * 1.6},44 L${-1 - wind * 1.2},41 L${-2 - wind * 1.3},50 C${12 - wind},44 ${24 - wind},36 30,18 Z" fill="#8d7f70" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M14,16 C${15 - wind},25 ${10 - wind},31 ${3 - wind * 1.4},38" fill="none" stroke="#d9cbb2" stroke-width="2.5" stroke-linecap="round"/>
  <path d="M-19,-5 C-19,-20 -4,-24 8,-20 C16,-17 20,-10 28,-5 C37,-1 40,5 38,11 C36,18 28,20 18,18 C8,18 0,20 -8,16 C-16,12 -19,4 -19,-5 Z" fill="url(#fur)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M37,3 C33,1 30,2 30,5" fill="none" stroke="${BLOOD}" stroke-width="3.4" stroke-linecap="round"/>
  <path d="M36,9 C28,14 14,13 5,4 C6,14 14,18.5 22,18 C30,18.5 36,15 36,9 Z" fill="#5c0812" stroke="${INK}" stroke-width="1.6" stroke-linejoin="round"/>
  <path d="M8.5,7.6 l3.4,5.4 l2.6,-3 l3.2,5 l2.8,-3.9 l3.4,4.2 l2.4,-4.6 l3.2,3.4 l1.6,-4 C25,13.4 15,12.6 8.5,7.6 Z" fill="#fffbe8"/>
  <path d="M11,-22 L16,-7 L11,9 L4,-6 Z" fill="${INK}"/>
  <path d="M3,-9 L19,-4 C17,1 8,2 3,-9 Z" fill="${POISON}" stroke="${INK}" stroke-width="1.6" stroke-linejoin="round"/><path d="M11.5,-6.4 L11,-1" stroke="${INK}" stroke-width="2.6" stroke-linecap="round"/>
  <path d="M0,-13 L20,-6" stroke="${INK}" stroke-width="3.6" stroke-linecap="round"/>
  <path d="M-12,-5 C-24,-10 -34,-5 -38,4 C-30,9 -18,7 -11,2 Z" fill="#cdbb9a" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M-15,-1 C-22,-3 -28,-1 -32,2" fill="none" stroke="${BLOOD}" stroke-width="3" stroke-linecap="round"/>
  <g transform="rotate(-9)">
    <path d="M-13,-22 L-15,-49 C-6,-53 10,-53 17,-49 L14,-22 Z" fill="url(#felt)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-13.4,-30 L-13,-22 L14,-22 L14.8,-30 C6,-27.5 -6,-27.5 -13.4,-30 Z" fill="${RED}"/>
    <path d="M-24,-21 C-10,-15 14,-15 26,-21 C26,-26 20,-24 14,-23 C4,-21 -4,-21 -13,-23 C-18,-24 -24,-26 -24,-21 Z" fill="#2c2233" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-10,-46 L-9,-33" stroke="#6d5b7a" stroke-width="2.6" stroke-linecap="round"/>
  </g>
  <path d="M-9,-14 C-14,-34 -32,-42 -48,-32 C-52,-28 -48,-24 -44,-27 C-34,-31 -25,-24 -21,-9 Z" fill="url(#horn)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M-13,-24 L-21,-18 M-21,-32 L-27,-25 M-32,-35 L-34,-29" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/>
</g>`;

const GOAT = `<defs>
  <linearGradient id="fur" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff8e6"/><stop offset="1" stop-color="#cdb994"/></linearGradient>
  <linearGradient id="horn" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#e8d2a0"/><stop offset="1" stop-color="#7a4a2a"/></linearGradient>
  <linearGradient id="felt" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#4a3b57"/><stop offset="1" stop-color="#1b1422"/></linearGradient>
  <linearGradient id="coat" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ea2438"/><stop offset="1" stop-color="#9b0f20"/></linearGradient></defs>`;

function goat({ near, far, nearArm, farArm, lift, wind, lean = 10, tilt = 4 }) {
    const lowest = Math.max(...[near, far].map(([t, k]) => legPoints([62, 0], t, k).a[1] + 8));
    const hip = [62, FLOOR - lift - lowest], neck = go(hip, 180 - lean, 36), shoulder = go(hip, 180 - lean, 30);
    const [hx, hy] = hip, [nx, ny] = neck;
    const tails = d => `<path d="M${hx - 9},${hy - 8} C${hx - 16},${hy + 2} ${hx - 24 - d},${hy + 8} ${hx - 36 - d},${hy + 14 - d * 0.6} L${hx - 25 - d},${hy + 18 - d * 0.4} L${hx - 24 - d * 0.7},${hy + 25 - d * 0.5} C${hx - 10},${hy + 20} ${hx},${hy + 12} ${hx + 4},${hy} Z" fill="${d > 9 ? BLOOD : '#7a0d1c'}" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>`;
    return arm(shoulder, ...farArm, false) + leg([hx + 2, hy], far, false) + tails(wind * 0.5) + leg([hx - 1, hy], near, true) + tails(wind) +
        `<path d="M${hx - 11},${hy + 3} L${nx - 13},${ny + 5} C${nx - 8},${ny - 5} ${nx + 9},${ny - 5} ${nx + 13},${ny + 6} L${hx + 12},${hy + 3} Z" fill="url(#coat)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>` +
        `<path d="M${nx + 4},${ny + 1} L${hx + 4},${hy + 1} L${hx + 11},${hy + 1} L${nx + 12},${ny + 5} Z" fill="#fff6e0"/><path d="M${nx + 4},${ny + 1} L${hx + 4},${hy + 1}" stroke="${GOLD}" stroke-width="2.6"/>` +
        times(3, i => `<circle cx="${nx + 9.5 - i * 1.6}" cy="${ny + 13 + i * 8}" r="1.7" fill="${INK}"/>`) +
        `<g transform="translate(${nx + 9},${ny - 13})">${head(wind, tilt)}</g>` + arm([shoulder[0] - 2, shoulder[1] + 1], ...nearArm, true);
}

const running = i => {
    const swing = Math.cos(i / 8 * 2 * Math.PI), bounce = Math.sin(i / 8 * 4 * Math.PI);
    return goat({ near: STRIDE[i], far: STRIDE[(i + 4) % 8], nearArm: [-12 - 42 * swing, 88], farArm: [-12 + 42 * swing, 88], lift: LIFT[i], wind: 10 + 3 * bounce, tilt: 4 + 2 * bounce });
};
const jumping = goat({ near: [66, 92], far: [-14, 74], nearArm: [-70, 70], farArm: [78, 62], lift: 7, wind: 3, lean: 16, tilt: -8 });

// ---- The sign on the menu ----

function sign() { // 720 x 400
    const word = (text, y, size, bend, space = 2) => {
        const id = `arc${y}`;
        const layer = (extra) => `<text font-family="Rye" font-size="${size}" letter-spacing="${space}" text-anchor="middle" ${extra}><textPath href="#${id}" startOffset="50%">${text}</textPath></text>`;
        return `<path id="${id}" d="M20,${y + bend} Q360,${y - bend} 700,${y + bend}" fill="none"/>` +
            `<g transform="translate(0 9)">${layer(`fill="#2b0308" stroke="#2b0308" stroke-width="20" stroke-linejoin="round"`)}</g>` +
            layer(`fill="none" stroke="${INK}" stroke-width="20" stroke-linejoin="round"`) + layer(`fill="none" stroke="#e0a030" stroke-width="11" stroke-linejoin="round"`) +
            layer(`fill="none" stroke="#3b050c" stroke-width="6" stroke-linejoin="round"`) + layer(`fill="url(#paint)"`);
    };
    const drip = (x, y, l) => `<path d="M${x - 5},${y} C${x - 4},${y + l * 0.5} ${x - 5},${y + l * 0.8} ${x},${y + l} C${x + 5},${y + l * 0.8} ${x + 4},${y + l * 0.5} ${x + 5},${y} Z" fill="${BLOOD}" stroke="${INK}" stroke-width="2"/>`;
    return `<defs><linearGradient id="paint" gradientUnits="userSpaceOnUse" x1="0" y1="30" x2="0" y2="360"><stop offset="0" stop-color="#fff3d2"/><stop offset=".3" stop-color="#f0d9a4"/><stop offset=".62" stop-color="#ff4a3a"/><stop offset="1" stop-color="#a30f22"/></linearGradient></defs>
      ${word('SIDE SCROLLER', 122, 82, 34)}${word('SPRINT', 290, 146, 22, 5)}
      ${[[176, 300, 44], [330, 288, 62], [418, 289, 36], [556, 302, 50]].map(d => drip(...d)).join('')}`;
}

const svg = (w, h, scale, body) => `<svg xmlns="http://www.w3.org/2000/svg" width="${w * scale}" height="${h * scale}" viewBox="0 0 ${w} ${h}">${body}</svg>`;
const strip = GOAT + [...Array(8).keys()].map(running).concat(jumping).map((f, i) => `<svg x="${i * W}" width="${W}" height="${H}">${f}</svg>`).join('');

const PICTURES = {
    sky: svg(1024, 1024, 1, sky()),
    moon: svg(300, 300, 2, moon()),
    fair_far: svg(1440, 260, 1.5, farFair()),
    fair_near: svg(1152, 176, 2, nearFair()),
    stage: svg(960, 229, 2, stage()),
    block_low: svg(40, 52, 6, mimic()),
    block_tall: svg(40, 78, 6, jack()),
    goat: svg(W * 9, H, 2, strip),
    goat_menu: svg(W, H, 3, GOAT + jumping),
    logo: svg(720, 400, 1.5, sign()),
};

(async () => {
    const browser = await chromium.launch();
    const page = await browser.newPage();
    for (const [name, picture] of Object.entries(PICTURES)) {
        await page.setContent(`<style>@font-face{font-family:Rye;src:url(data:font/ttf;base64,${FONT})}body{margin:0}</style>${picture.replace('<svg', '<svg id="all" style="display:block"')}`);
        await page.evaluate(() => document.fonts.load('20px Rye'));
        await page.locator('#all').screenshot({ path: path.join(process.argv[2], `${name}.png`), omitBackground: true });
    }
    await browser.close();
})();
