// Draws every picture in the game. To change the look, edit this file and run:
//     node carnival.js <output folder> [names of pictures, or all of them]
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

/** [stops] from the zenith down to the horizon, and the red, green and blue (0 to 1) of the smoke. */
function sky(stops = ['#040206', '#14060f', '#3a0a16', '#7d1719'], smoke = [0.62, 0.08, 0.13]) {
    const r = dice(77);
    const bat = (x, y, s) => `<path transform="translate(${x} ${y}) scale(${s})" fill="${INK}" d="M0,2 C-3,-3 -5,-5 -5,-9 L-2,-6 L2,-6 L5,-9 C5,-5 3,-3 0,2 M-3,-3 C-10,-13 -22,-13 -31,-8 C-25,-7 -23,-3 -23,1 C-18,-3 -14,-1 -12,3 C-9,-1 -5,0 0,6 C5,0 9,-1 12,3 C14,-1 18,-3 23,1 C23,-3 25,-7 31,-8 C22,-13 10,-13 3,-3 Z"/>`;
    return `<defs>
      <linearGradient id="night" x1="0" y1="0" x2="0" y2="1">${stops.map((c, i) => `<stop offset="${[0, 0.45, 0.78, 1][i]}" stop-color="${c}"/>`).join('')}</linearGradient>
      <filter id="smoke" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".0028 .009" numOctaves="5" seed="8"/><feColorMatrix values="${smoke.map(c => `0 0 0 0 ${c}`).join('  ')}  2.6 0 0 0 -1.22"/></filter>
      <filter id="dark" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".003 .012" numOctaves="4" seed="21"/><feColorMatrix values="0 0 0 0 .02  0 0 0 0 .01  0 0 0 0 .02  0 3 0 0 -1.35"/></filter>
    </defs>
    <rect width="1024" height="1024" fill="url(#night)"/>
    ${times(110, () => `<circle cx="${r(0, 1024)}" cy="${r(0, 640)}" r="${r(0.5, 1.6)}" fill="${BONE}" opacity="${r(0.2, 0.75)}"/>`)}
    <rect width="1024" height="1024" filter="url(#smoke)" opacity=".55"/><rect width="1024" height="1024" filter="url(#dark)" opacity=".75"/>
    ${bat(330, 560, 0.75)}${bat(385, 600, 0.5)}${bat(290, 640, 0.42)}${bat(560, 500, 0.45)}`;
}

/** The inside of the big top: striped cloth up to the middle pole, and spotlights. */
function insideTent() {
    const top = [512, 60], n = 26;
    const at = i => -1100 + i * (3224 / n);
    return `<defs><radialGradient id="gloom" cx=".5" cy=".95" r=".95"><stop offset="0" stop-color="#ff9a3a" stop-opacity=".28"/><stop offset=".5" stop-color="#1a0408" stop-opacity=".45"/><stop offset="1" stop-color="#060103" stop-opacity=".93"/></radialGradient>
      <linearGradient id="beam" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff2c0" stop-opacity=".55"/><stop offset="1" stop-color="#fff2c0" stop-opacity=".04"/></linearGradient></defs>
    <rect width="1024" height="1024" fill="#2a060c"/>
    ${times(n, i => `<path d="M${top} Q${(top[0] + at(i)) / 2},${620} ${at(i)},1040 L${at(i + 1)},1040 Q${(top[0] + at(i + 1)) / 2},${620} ${top} Z" fill="${i % 2 ? '#8d8068' : '#7c0f1d'}"/>`)}
    <rect width="1024" height="1024" fill="url(#gloom)"/>
    <path d="M190,150 L-60,1024 L330,1024 Z M834,150 L700,1024 L1090,1024 Z M512,120 L400,1024 L640,1024 Z" fill="url(#beam)"/>
    ${[[190, 150], [834, 150], [512, 120]].map(([x, y]) => `<path d="M${x - 16},${y - 22} h32 l8,34 h-48 Z" fill="${INK}"/>${bulb(x, y + 14, 9, '#fff2c0')}`).join('')}
    <path d="M0,330 Q256,450 512,300 Q768,450 1024,330" fill="none" stroke="${INK}" stroke-width="3"/>
    ${times(31, i => { const t = (i + 1) / 32, x = 1024 * t, u = (t * 2) % 1, y = (t < 0.5 ? 330 - 30 * u : 300 + 30 * u) + 4 * 67 * u * (1 - u); return `<path d="M${x - 11},${y} h22 l-11,26 Z" fill="${[RED, GOLD, BONE][i % 3]}" opacity=".8"/>`; })}`;
}

/** [face] from light to dark. The Ringmaster is the moon with a hat and a moustache. */
function moon({ face = ['#ffe9b4', '#f0a75c', '#a22a22'], cracked = false, ringmaster = false } = {}) { // 300 x 300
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
      <radialGradient id="face" cx=".38" cy=".32" r=".8"><stop offset="0" stop-color="${face[0]}"/><stop offset=".55" stop-color="${face[1]}"/><stop offset="1" stop-color="${face[2]}"/></radialGradient>
      <filter id="stone"><feTurbulence type="fractalNoise" baseFrequency=".022" numOctaves="4" seed="4"/><feColorMatrix values="0 0 0 0 .35  0 0 0 0 .06  0 0 0 0 .06  1.9 0 0 0 -.85"/><feComposite in2="SourceGraphic" operator="in"/></filter>
    </defs>
    <circle cx="150" cy="150" r="140" fill="url(#face)"/><circle cx="150" cy="150" r="140" filter="url(#stone)" opacity=".75"/>
    ${[[64, 92, 13], [226, 66, 10], [150, 40, 15], [246, 140, 9], [44, 150, 8], [196, 252, 11], [104, 262, 9]].map(([x, y, s]) => `<circle cx="${x}" cy="${y}" r="${s}" fill="#7c2018" opacity=".35"/><path d="M${x - s},${y} A${s},${s} 0 0 0 ${x + s},${y}" fill="none" stroke="#ffe2a0" stroke-width="1.5" opacity=".45"/>`).join('')}
    ${eye(1)}${eye(-1)}
    <path d="M150,132 L141,158 L159,158 Z" fill="#2a0508"/>
    <path d="M52,166 C96,190 204,190 248,166 C240,236 196,256 150,256 C104,256 60,236 52,166 Z" fill="#2a0508" transform="translate(0 -8)"/>
    ${times(11, tooth)}
    ${cracked ? `<path d="M196,10 L180,62 L212,96 L188,140 L240,176 L290,170 M180,62 L128,84 L112,60 L60,46 M188,140 L150,156 L128,206 L142,290 M212,96 L262,84" fill="none" stroke="#f4fbff" stroke-width="3" opacity=".85"/><path d="M196,10 L180,62 L212,96 L188,140 L240,176 L290,170" fill="none" stroke="${INK}" stroke-width="1.2" transform="translate(3 2)"/>` : ''}
    ${ringmaster ? `<path d="M150,164 C136,150 104,156 92,176 C80,192 58,190 50,172 C46,200 74,216 100,200 C122,188 138,184 150,178 C162,184 178,188 200,200 C226,216 254,200 250,172 C242,190 220,192 208,176 C196,156 164,150 150,164 Z" fill="${INK}"/><path d="M100,196 C120,184 136,180 148,174 M200,196 C180,184 164,180 152,174" stroke="#5a3a4a" stroke-width="2.5" fill="none"/>` : ''}`;
}

/** 300 x 170, for the Ringmaster moon. */
const giantHat = () => `<defs><linearGradient id="silk" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#4a3b57"/><stop offset=".5" stop-color="#221a2b"/><stop offset="1" stop-color="#0f0a14"/></linearGradient></defs>
    <path d="M78,150 L66,18 C110,4 190,4 234,18 L222,150 Z" fill="url(#silk)" stroke="${INK}" stroke-width="4"/><path d="M75,112 L78,150 L222,150 L225,112 C180,124 120,124 75,112 Z" fill="${RED}"/>
    <path d="M8,140 C70,166 230,166 292,140 C290,120 262,122 224,138 C180,150 120,150 76,138 C38,122 10,120 8,140 Z" fill="#2c2233" stroke="${INK}" stroke-width="4"/><path d="M88,28 L98,100" stroke="#7d6a8c" stroke-width="8" stroke-linecap="round" opacity=".7"/>`;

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

function farFair(dark = '#22070f', wheels = '#2b0913', lights = ['#ff8a3c', '#ff5a4a']) { // 1440 x 260, repeats sideways
    const H = 260;
    const rail = x => H - 60 - 62 * Math.sin(x / 720 * 2 * Math.PI) - 34 * Math.sin(x / 360 * 2 * Math.PI + 1);
    const track = [...Array(181).keys()].map(i => [i * 8, rail(i * 8)]);
    return FAIR + `<g opacity=".95">
      <polyline points="${track.join(' ')}" fill="none" stroke="${dark}" stroke-width="4"/><polyline points="${track.map(([x, y]) => [x, y + 8]).join(' ')}" fill="none" stroke="${dark}" stroke-width="2"/>
      <path d="${track.filter((_, i) => i % 3 === 0).map(([x, y], i) => `M${x},${y} V${H} M${x},${y + 14} l24,40`).join(' ')}" stroke="${dark}" stroke-width="1.8" fill="none"/></g>
      ${wheel(330, 112, 98, wheels, lights[0])}${wheel(1080, 138, 74, wheels, lights[1])}
      <path d="M690,${H} V70 L700,40 L710,70 V${H} Z M682,${H} h36 v-26 h-36 Z M686,78 h28 v10 h-28 Z" fill="${wheels}"/>${bulb(700, 38, 3, lights[1])}
      ${times(9, i => bulb(700, 96 + i * 15, 1.3, lights[0]))}
      <rect y="${H - 14}" width="1440" height="14" fill="${dark}"/>`;
}

const NEAR = 176;
const fence = colour => times(144, i => `<path d="M${i * 8 + 1},${NEAR} v-15 l2.5,-5 l2.5,5 v15 Z" fill="${colour}"/>`) + `<rect y="${NEAR - 10}" width="1152" height="2.5" fill="${colour}"/>`;
const flame = (x, y, s) => `<g transform="translate(${x} ${y}) scale(${s})"><path d="M0,0 C-16,-2 -20,-18 -12,-30 C-11,-22 -7,-22 -6,-26 C-9,-40 0,-48 3,-60 C6,-46 18,-38 14,-22 C18,-24 19,-28 18,-32 C26,-16 18,-2 0,0 Z" fill="#ff5a1a"/><path d="M1,0 C-9,-2 -11,-12 -5,-20 C-3,-14 0,-18 2,-32 C6,-22 13,-14 9,-6 C7,-2 5,0 1,0 Z" fill="#ffd24a"/></g>`;

function nearFair([b, r, p] = ['#cdb48c', '#8e1220', '#3d1238'], burning = false) { // 1152 x 176, repeats sideways
    const H = NEAR;
    const string = (x1, y1, x2, y2, n) => {
        const at = t => [x1 + (x2 - x1) * t, y1 + (y2 - y1) * t + 26 * Math.sin(Math.PI * t)];
        const colours = [GOLD, '#ff5a4a', POISON];
        return `<path d="M${x1},${y1} Q${(x1 + x2) / 2},${(y1 + y2) / 2 + 52} ${x2},${y2}" stroke="${INK}" stroke-width="1.3" fill="none"/>` + times(n - 1, i => bulb(...at((i + 1) / n), 1.8, colours[i % 3]));
    };
    const post = x => `<path d="M${x},${H} V62" stroke="${INK}" stroke-width="4"/>${bulb(x, 60, 3)}`;
    const booth = x => `<path d="M${x},${H} V${H - 62} H${x + 54} V${H} Z" fill="#2a0c14"/>${times(6, i => `<path d="M${x - 6 + i * 11},${H - 74} h11 v12 q-5.5,9 -11,0 Z" fill="${i % 2 ? b : r}"/>`)}
      <rect x="${x + 10}" y="${H - 54}" width="34" height="20" fill="url(#inside)"/><path d="M${x + 27},${H - 51} c-6,0 -8,4 -8,9 l3,3 v5 h10 v-5 l3,-3 c0,-5 -2,-9 -8,-9" fill="${INK}"/>
      <text x="${x + 27}" y="${H - 21}" font-family="Rye" font-size="9" text-anchor="middle" fill="${GOLD}">TICKETS</text>`;
    const d = dice(12);
    // Flames sit on the roofs: `t` goes from the top of the tent down to its edge, on one side.
    const roof = (x, w, h, t, side) => { const top = H - h, eave = H - h * 0.42; return [x + side * (2 * t * (1 - t) * 0.16 * w + t * t * w / 2), (1 - t) ** 2 * top + 2 * t * (1 - t) * (eave - (eave - top) * 0.36) + t * t * eave]; };
    const fire = burning ? [[470, 150, 104], [1010, 170, 112], [196, 290, 160], [760, 236, 138]].map(([x, w, h]) => [[0.45, -1], [0.62, 1], [0.8, -1], [0.95, 1], [0.35, 1]].slice(0, w > 200 ? 5 : 2).map(([t, side]) => { const [fx, fy] = roof(x, w, h, t, side); return flame(fx, fy + 5, d(0.45, 0.85)); }).join('')).join('') + times(18, i => flame(34 + i * 64, H - 2, d(0.35, 0.8))) : '';
    return FAIR + tent(470, H, 150, 104, p, b, 3) + tent(1010, H, 170, 112, p, b, 4) +
        tent(196, H, 290, 160, r, b, 1) + tent(760, H, 236, 138, r, b, 2) +
        booth(384) + booth(900) + string(560, 62, 640, 72, 5) + string(350, 90, 560, 62, 9) + string(1080, 66, 1150, 74, 5) + string(880, 74, 1080, 66, 9) +
        post(560) + post(1080) + fence('#1a0810') + fire;
}

/** A gilded mirror. What it shows is a goat, but not quite. */
function mirror(x, w, h, shape, seed) {
    const y = NEAR - 14 - h, r = dice(seed);
    const glass = { arch: `M${x},${y + h} V${y + w / 2} A${w / 2},${w / 2} 0 0 1 ${x + w},${y + w / 2} V${y + h} Z`, oval: `M${x},${y + h / 2} a${w / 2},${h / 2} 0 1 1 ${w},0 a${w / 2},${h / 2} 0 1 1 ${-w},0 Z`, tall: `M${x},${y + h} V${y + 12} L${x + w / 2},${y} L${x + w},${y + 12} V${y + h} Z` }[shape];
    const id = `glass${x}`, sx = w / 64 * r(0.7, 1.1), sy = h / 100 * r(0.75, 1.05);
    return `<clipPath id="${id}"><path d="${glass}"/></clipPath><g clip-path="url(#${id})"><rect x="${x}" y="${y}" width="${w}" height="${h}" fill="url(#silver)"/>
        <g transform="translate(${x + w / 2} ${y + h}) scale(${sx} ${sy})" fill="#0d0a1c"><path d="M-24,0 C-26,-34 -14,-38 -10,-44 C-18,-50 -18,-62 -12,-68 C-22,-74 -26,-86 -20,-94 C-18,-84 -10,-78 -6,-74 H6 C10,-78 18,-84 20,-94 C26,-86 22,-74 12,-68 C18,-62 18,-50 10,-44 C14,-38 26,-34 24,0 Z"/><path d="M-9,-60 l7,4 l-7,3 Z M9,-60 l-7,4 l7,3 Z" fill="${POISON}"/><path d="M-7,-48 l3,4 l2.5,-3.4 l2,3.4 l2,-3.4 l2.5,3.4 l2.5,-4 Z" fill="${BONE}"/></g>
        <path d="M${x + w * 0.1},${y + h} L${x + w * 0.55},${y} h${w * 0.16} L${x + w * 0.26},${y + h} Z" fill="#fff" opacity=".2"/></g>
      <path d="${glass}" fill="none" stroke="${INK}" stroke-width="7"/><path d="${glass}" fill="none" stroke="#d99a34" stroke-width="4.5"/><path d="${glass}" fill="none" stroke="#ffe3a0" stroke-width="1"/>`;
}

function nearMirrors() {
    const H = NEAR, wall = '#241038';
    const shapes = [[26, 62, 104, 'arch'], [110, 46, 118, 'tall'], [178, 70, 92, 'oval'], [266, 52, 112, 'arch'], [516, 58, 104, 'oval'], [594, 44, 120, 'tall'], [660, 74, 98, 'arch'], [756, 50, 114, 'oval'], [826, 62, 104, 'tall'], [908, 66, 96, 'arch'], [996, 48, 116, 'oval'], [1064, 62, 104, 'arch']];
    return FAIR + `<defs><linearGradient id="silver" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#d6f4ff"/><stop offset=".45" stop-color="#58a8c4"/><stop offset="1" stop-color="#2b3f86"/></linearGradient></defs>
      <path d="M0,${H} V48 ${times(24, i => `q24,-22 48,0 `)}V${H} Z" fill="${wall}"/><path d="M0,49 ${times(24, i => `q24,-22 48,0 `)}" fill="none" stroke="#b87a2a" stroke-width="3"/>
      ${times(25, i => bulb(i * 48, 50, 2.2, i % 2 ? '#7fe9ff' : '#ff7ae0'))}
      ${shapes.map((m, i) => mirror(...m, 31 + i * 7)).join('')}
      <path d="M336,${H} V58 Q416,2 496,58 V${H} Z" fill="#3a1450" stroke="${INK}" stroke-width="2"/><path d="M336,60 Q416,4 496,60" fill="none" stroke="#d99a34" stroke-width="4"/>
      <path d="M374,${H} V104 a42,34 0 0 1 84,0 V${H} Z" fill="#0a0414" stroke="#d99a34" stroke-width="3"/><path d="M396,112 l14,7 l-14,6 Z M436,112 l-14,7 l14,6 Z" fill="#7fe9ff"/><path d="M394,134 q22,16 44,0 l-5,9 l-5,-4 l-4,6 l-4,-6 l-4,6 l-4,-6 l-4,6 l-4,-6 l-5,4 Z" fill="${BONE}"/>
      <text x="416" y="50" font-family="Rye" font-size="15" text-anchor="middle" fill="${GOLD}">HALL OF</text><text x="416" y="66" font-family="Rye" font-size="15" text-anchor="middle" fill="${GOLD}">MIRRORS</text>${fence('#12081e')}`;
}

function nearGhosts() {
    const H = NEAR, dark = '#0c1a14', wall = '#17291f', r = dice(41);
    const house = (x, w, h) => { const lean = r(-5, 5); return `<path d="M${x},${H} L${x + lean},${H - h} L${x + w / 2 + lean},${H - h - w * 0.62} L${x + w + lean},${H - h} L${x + w},${H} Z" fill="${wall}" stroke="${dark}" stroke-width="2"/><path d="M${x - 6 + lean},${H - h + 3} L${x + w / 2 + lean},${H - h - w * 0.68} L${x + w + 6 + lean},${H - h + 3}" fill="none" stroke="${dark}" stroke-width="5"/>
        ${times(Math.floor(h / 34), i => times(2, j => { const wx = x + w * (0.2 + j * 0.38) + lean * 0.6, wy = H - h + 10 + i * 32, lit = r(0, 1) > 0.35; return `<path d="M${wx},${wy + 18} V${wy + 6} q${w * 0.11},-10 ${w * 0.22},0 V${wy + 18} Z" fill="${lit ? '#c8ff6a' : '#060d09'}"/><path d="M${wx + w * 0.11},${wy} v18 M${wx},${wy + 10} h${w * 0.22}" stroke="${dark}" stroke-width="2"/>`; }))}`; };
    const grave = (x, s) => `<path d="M${x},${H} v${-24 * s} q${10 * s},${-13 * s} ${20 * s},0 v${24 * s} Z" fill="#3b4f45" stroke="${dark}" stroke-width="1.5"/><text x="${x + 10 * s}" y="${H - 12 * s}" font-family="Rye" font-size="${8 * s}" text-anchor="middle" fill="${dark}">RIP</text>`;
    const tree = (x, f) => `<path transform="translate(${x} ${H}) scale(${f} 1)" d="M-5,0 C-3,-30 -8,-46 -4,-66 M-5,-44 C-16,-56 -24,-58 -28,-74 M-20,-60 C-28,-60 -34,-62 -38,-70 M-4,-62 C-6,-80 6,-88 6,-104 M-3,-54 C8,-64 18,-64 24,-82 M14,-68 C24,-68 28,-72 34,-70" fill="none" stroke="${dark}" stroke-width="5" stroke-linecap="round"/>`;
    const car = (x, last) => `<path d="M${x},${H - 14} q-6,-26 8,-30 h36 q12,4 8,30 Z" fill="#5a1230" stroke="${dark}" stroke-width="2"/><path d="M${x + 4},${H - 30} h46" stroke="${GOLD}" stroke-width="2.5"/><circle cx="${x + 12}" cy="${H - 11}" r="6" fill="${dark}" stroke="#7a8a7a" stroke-width="1.5"/><circle cx="${x + 42}" cy="${H - 11}" r="6" fill="${dark}" stroke="#7a8a7a" stroke-width="1.5"/>
        <path d="M${x + 16},${H - 44} v-8 a11,11 0 1 1 22,0 v8 Z" fill="${BONE}" stroke="${dark}" stroke-width="1.5"/><circle cx="${x + 22}" cy="${H - 54}" r="3" fill="${dark}"/><circle cx="${x + 32}" cy="${H - 54}" r="3" fill="${dark}"/><path d="M${x + 21},${H - 46} h12" stroke="${dark}" stroke-width="2" stroke-dasharray="1.6 1.4"/>${last ? '' : `<path d="M${x + 53},${H - 18} h10" stroke="${dark}" stroke-width="3"/>`}`;
    const ghost = (x, y, s) => `<g transform="translate(${x} ${y}) scale(${s})" opacity=".85"><path d="M-16,30 C-20,-26 20,-26 16,30 l-6,-7 l-5,8 l-5,-8 l-5,8 l-5,-8 Z" fill="#d9ffe0"/><ellipse cx="-6" cy="-1" rx="3.4" ry="5" fill="${dark}"/><ellipse cx="6" cy="-1" rx="3.4" ry="5" fill="${dark}"/><ellipse cx="0" cy="11" rx="3.5" ry="5.5" fill="${dark}"/></g>`;
    return FAIR + tree(60, 1) + house(96, 74, 70) + house(182, 60, 96) + tree(286, -1) + house(560, 66, 88) + house(640, 84, 58) + tree(770, 1) + house(960, 70, 92) + house(1044, 64, 64) +
        // The way in: a skull that swallows the train.
        `<path d="M316,${H} C300,70 340,18 414,18 C488,18 528,70 512,${H} Z" fill="#d8d3b0" stroke="${dark}" stroke-width="3"/><path d="M340,78 C346,54 386,56 392,82 C388,104 348,104 340,78 Z M436,82 C442,56 482,54 488,78 C480,104 440,104 436,82 Z M414,96 l-10,20 h20 Z" fill="${dark}"/><circle cx="368" cy="82" r="7" fill="${POISON}"/><circle cx="462" cy="82" r="7" fill="${POISON}"/>
         <path d="M356,${H} v-26 q58,-38 116,0 v26 Z" fill="#050a07"/>${times(8, i => `<path d="M${359 + i * 14},${H - 30 - 13 * Math.sin((i + 0.5) / 8 * Math.PI)} h12 l-6,15 Z" fill="${BONE}"/>`)}
         <text x="414" y="48" font-family="Rye" font-size="15" text-anchor="middle" fill="#5c0812">GHOST TRAIN</text>` +
        car(824) + car(888, true) + ghost(256, 60, 0.7) + ghost(738, 66, 0.85) + ghost(1130, 50, 0.6) +
        [[20, 1], [272, 0.9], [536, 1.1], [734, 0.9], [796, 0.8], [1118, 1]].map(g => grave(...g)).join('') + `<path d="M0,${H - 4} H1152" stroke="#7a8a7a" stroke-width="2.5"/>` + times(48, i => `<path d="M${i * 24 + 6},${H} v-5" stroke="${dark}" stroke-width="5"/>`);
}

function nearStrength() {
    const H = NEAR, dark = '#1c0a06', r = dice(23);
    const striker = (x, h) => `<path d="M${x - 9},${H} V${H - h} h18 V${H} Z" fill="${BONE}" stroke="${dark}" stroke-width="2"/>${times(7, i => `<rect x="${x - 7}" y="${H - h + 14 + i * (h - 24) / 7}" width="14" height="${(h - 24) / 7 - 2}" fill="${['#ff3b2a', '#ff7a1a', '#ffb52e', '#ffe08a', '#c98a3a', '#8a4a22', '#4a2414'][i]}"/>`)}
        <circle cx="${x}" cy="${H - h - 4}" r="11" fill="${GOLD}" stroke="${dark}" stroke-width="2"/><circle cx="${x}" cy="${H - h - 4}" r="3.5" fill="${dark}"/><path d="M${x - 24},${H} h48 l-6,-10 h-36 Z" fill="${RED}" stroke="${dark}" stroke-width="1.5"/>`;
    const poster = (x, text, tilt) => `<g transform="translate(${x} ${H - 66}) rotate(${tilt})"><rect x="-27" y="-38" width="54" height="76" fill="#d9bf8c" stroke="${dark}" stroke-width="2"/><path d="M-17,16 C-19,-2 -10,-4 -5,-5 C-8,-18 8,-18 5,-5 C10,-4 19,-2 17,16 Z" fill="#7c1a14"/><path d="M-22,-23 H22" stroke="${dark}" stroke-width="3"/><circle cx="-22" cy="-23" r="6" fill="${dark}"/><circle cx="22" cy="-23" r="6" fill="${dark}"/><path d="M-15,2 L-18,-22 M15,2 L18,-22" stroke="#7c1a14" stroke-width="5"/><text y="31" font-family="Rye" font-size="9" text-anchor="middle" fill="#5a1015">${text}</text></g>`;
    const crowd = times(64, i => { const x = i * 18 + r(-3, 3), h = r(18, 34); return `<path d="M${x - 11},${H} C${x - 12},${H - h + 9} ${x - 6},${H - h + 8} ${x - 5},${H - h + 5} C${x - 8},${H - h - 9} ${x + 8},${H - h - 9} ${x + 5},${H - h + 5} C${x + 6},${H - h + 8} ${x + 12},${H - h + 9} ${x + 11},${H} Z" fill="${dark}"/>` + (r(0, 1) > 0.45 ? `<circle cx="${x - 2.4}" cy="${H - h}" r="1.4" fill="#ff7a1a"/><circle cx="${x + 2.4}" cy="${H - h}" r="1.4" fill="#ff7a1a"/>` : ''); });
    const booth = x => `<path d="M${x},${H} V84 H${x + 150} V${H} Z" fill="#3a140c" stroke="${dark}" stroke-width="2"/>${times(10, i => `<path d="M${x - 10 + i * 17},66 h17 v20 q-8.5,14 -17,0 Z" fill="${i % 2 ? '#e0c890' : '#c2401a'}" stroke="${dark}" stroke-width="1"/>`)}<rect x="${x + 6}" y="42" width="138" height="22" fill="#7c1a14" stroke="${GOLD}" stroke-width="2"/><text x="${x + 75}" y="58" font-family="Rye" font-size="10.5" text-anchor="middle" fill="${GOLD}">TEST YOUR STRENGTH</text>${times(9, i => bulb(x + 8 + i * 17, 40, 2))}<rect x="${x + 14}" y="104" width="122" height="52" fill="url(#inside)"/>
        ${times(4, i => `<path d="M${x + 22 + i * 30},150 h18" stroke="${dark}" stroke-width="3"/><circle cx="${x + 22 + i * 30}" cy="150" r="7" fill="${dark}"/><circle cx="${x + 40 + i * 30}" cy="150" r="7" fill="${dark}"/>`)}`;
    return FAIR + booth(150) + booth(720) + striker(90, 150) + striker(372, 128) + striker(640, 156) + striker(960, 138) + poster(450, 'MIGHTY', -4) + poster(520, 'CRUEL', 3) + poster(585, 'HUNGRY', -2) + poster(1036, 'BEWARE', 4) + poster(1104, 'STRONG', -3) + crowd;
}

function nearStands() {
    const H = NEAR, r = dice(61);
    const row = (y, size, colour, eyes, n) => times(n, i => {
        const w = 1152 / n, x = (i + 0.5) * w + r(-3, 3), top = y - size * r(0.9, 1.25), kind = Math.floor(r(0, 5));
        const hat = kind === 0 ? `<path d="M${x - size * 0.32},${top + 2} h${size * 0.64} v${-size * 0.12} h${-size * 0.14} v${-size * 0.4} h${-size * 0.36} v${size * 0.4} h${-size * 0.14} Z" fill="${colour}"/>` : kind === 1 ? `<path d="M${x - size * 0.2},${top + 2} L${x},${top - size * 0.6} L${x + size * 0.2},${top + 2} Z" fill="${colour}"/>` : kind === 2 ? `<path d="M${x - size * 0.2},${top + 4} q${-size * 0.3},${-size * 0.1} ${-size * 0.2},${-size * 0.45} q${size * 0.12},${size * 0.2} ${size * 0.3},${size * 0.2} Z M${x + size * 0.2},${top + 4} q${size * 0.3},${-size * 0.1} ${size * 0.2},${-size * 0.45} q${-size * 0.12},${size * 0.2} ${-size * 0.3},${size * 0.2} Z" fill="${colour}"/>` : '';
        return `<path d="M${x - w * 0.62},${y + size} C${x - w * 0.6},${y} ${x - size * 0.2},${y - size * 0.1} ${x - size * 0.18},${top + size * 0.55} C${x - size * 0.4},${top - size * 0.08} ${x + size * 0.4},${top - size * 0.08} ${x + size * 0.18},${top + size * 0.55} C${x + size * 0.2},${y - size * 0.1} ${x + w * 0.6},${y} ${x + w * 0.62},${y + size} Z" fill="${colour}"/>${hat}` +
            (r(0, 1) > 0.25 ? `<circle cx="${x - size * 0.11}" cy="${top + size * 0.3}" r="${size * 0.055}" fill="${eyes}"/><circle cx="${x + size * 0.11}" cy="${top + size * 0.3}" r="${size * 0.055}" fill="${eyes}"/>` : '');
    });
    return FAIR + `<path d="M0,${H} V62 H1152 V${H} Z" fill="#2a0810"/>` + row(64, 26, '#3a0e18', '#ffb04a', 40) + `<rect y="84" width="1152" height="6" fill="#5a1a1c"/>` + row(98, 32, '#250810', '#ffd24a', 34) + `<rect y="122" width="1152" height="6" fill="#421216"/>` + row(136, 38, '#14040a', '#ff5a3a', 28) +
        // The edge of the ring.
        times(24, i => `<rect x="${i * 48}" y="${H - 24}" width="48" height="24" fill="${i % 2 ? '#d8c39c' : '#a11124'}"/><path d="M${i * 48 + 24},${H - 20} l3,6 l6,1 l-4.5,4 l1,6 l-5.5,-3 l-5.5,3 l1,-6 l-4.5,-4 l6,-1 Z" fill="${i % 2 ? '#a11124' : GOLD}"/>`) + `<rect y="${H - 26}" width="1152" height="3" fill="${GOLD}"/>`;
}

function farRigging() { // 1440 x 260: high wires and platforms under the big top
    const dark = '#1c060b', pole = x => `<path d="M${x - 5},260 V0 h10 V260 Z" fill="${dark}"/>${times(8, i => `<path d="M${x - 5},${20 + i * 32} l10,14" stroke="#7c0f1d" stroke-width="5"/>`)}<path d="M${x - 34},92 h68 v7 h-68 Z" fill="${dark}"/><path d="M${x - 30},99 L${x},130 L${x + 30},99" stroke="${dark}" stroke-width="3" fill="none"/>${bulb(x - 30, 90, 2.5)}${bulb(x + 30, 90, 2.5)}`;
    const wire = (a, b) => `<path d="M${a},90 Q${(a + b) / 2},112 ${b},90" stroke="${dark}" stroke-width="2.5" fill="none"/>`;
    const walker = x => `<g transform="translate(${x} 101)" fill="${dark}"><path d="M-3,0 L-1,-22 L-5,-40 h10 L1,-22 L5,0 L2,0 L0,-16 L-1,0 Z"/><circle cy="-46" r="6"/><path d="M-6,-50 h12 l-2,-10 h-8 Z"/><path d="M-46,-30 Q0,-36 46,-30" stroke="${dark}" stroke-width="2.5" fill="none"/></g><circle cx="${x - 2}" cy="55" r="1.2" fill="${GOLD}"/><circle cx="${x + 2}" cy="55" r="1.2" fill="${GOLD}"/>`;
    return pole(180) + pole(660) + pole(1140) + wire(210, 630) + wire(690, 1110) + wire(1170, 1650) + wire(-270, 150) + walker(440) + walker(960);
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

const tomb = () => // 40 x 52: rest in pieces
    `<path d="M4,51 V20 C4,2 36,2 36,20 V51 Z" fill="#6c7f74" stroke="${INK}" stroke-width="1.4"/><path d="M8,49 V21 C8,7 32,7 32,21 V49 Z" fill="#4f6157" stroke="#93a79a" stroke-width="1"/>
     <ellipse cx="14" cy="22" rx="4" ry="5" fill="${INK}"/><ellipse cx="26" cy="22" rx="4" ry="5" fill="${INK}"/><circle cx="14" cy="23" r="1.8" fill="${POISON}"/><circle cx="26" cy="23" r="1.8" fill="${POISON}"/>
     <path d="M10,32 C15,36 25,36 30,32 C29,42 25,45 20,45 C15,45 11,42 10,32 Z" fill="${INK}"/><path d="M11.5,33.5 l2.4,4 l2,-2.6 l2,3.4 l2.1,-2.8 l2.1,2.8 l2,-3.4 l2,2.6 l2.4,-4 C24,36.4 16,36.4 11.5,33.5 Z" fill="${BONE}"/>
     <path d="M30,4 L26,13 L31,17 M2,51 q3,-7 6,0 q2,-9 6,0 M27,51 q3,-8 6,0 q2,-6 5,0" fill="none" stroke="${INK}" stroke-width="1.4"/><path d="M2,51.5 q3,-7 5,0 q3,-9 6,0 M28,51.5 q3,-8 5,0 q2,-6 5,0" fill="none" stroke="#5d8a3a" stroke-width="2"/>`;

const shard = () => // 40 x 52: broken mirror
    `<path d="M3,51 L1,30 L10,12 L17,28 L22,1 L31,22 L38,16 L39,51 Z" fill="#7fd3ea" stroke="${INK}" stroke-width="1.6" stroke-linejoin="round"/>
     <path d="M10,12 L17,28 L11,51 L3,51 L1,30 Z" fill="#b9ecf8"/><path d="M22,1 L31,22 L24,51 L11,51 L17,28 Z" fill="#4a9cc0"/><path d="M31,22 L38,16 L39,51 L24,51 Z" fill="#8fdcf0"/>
     <path d="M10,12 L17,28 L11,51 M22,1 L17,28 M31,22 L24,51" fill="none" stroke="${INK}" stroke-width="1.2"/><path d="M20,12 L15,38 M6,24 L4,44 M35,24 L31,46" stroke="#fff" stroke-width="1.6" opacity=".8"/>
     <path d="M9,33 L18,37 L10,40 Z M31,33 L22,37 L30,40 Z" fill="${RED}" stroke="${INK}" stroke-width="1"/>`;

const pedestal = () => // 40 x 52: what the elephant stood on
    `<path d="M6,12 H34 L39,51 H1 Z" fill="${RED}" stroke="${INK}" stroke-width="1.4"/>${times(3, i => `<path d="M${9.5 + i * 8.4},12 h4.2 l${(i - 1) * 1.6 + 0.6},39 h-6 Z" fill="${BONE}"/>`)}
     <path d="M4,4 H36 V13 H4 Z" fill="${GOLD}" stroke="${INK}" stroke-width="1.4"/><path d="M1,45 H39 V51 H1 Z" fill="${GOLD}" stroke="${INK}" stroke-width="1.2"/>
     <path d="M20,18 l3.4,8 l8.6,.8 l-6.6,5.8 l2,8.6 l-7.4,-4.6 l-7.4,4.6 l2,-8.6 l-6.6,-5.8 l8.6,-.8 Z" fill="${INK}"/><circle cx="17" cy="30" r="1.8" fill="${POISON}"/><circle cx="23" cy="30" r="1.8" fill="${POISON}"/>${times(4, i => bulb(8 + i * 8, 8.5, 1.4))}`;

const crank = () => // 40 x 46: the box a jack is in
    `<rect x="2" y="8" width="36" height="37" fill="#3d1238" stroke="${INK}" stroke-width="1.4"/><path d="M20,12 L34,26.5 L20,41 L6,26.5 Z" fill="${GOLD}" stroke="${INK}" stroke-width="1"/><path d="M20,17 c-6,0 -7,4 -6,7 M20,17 c8,0 8,9 0,11 v3" fill="none" stroke="${INK}" stroke-width="3.6"/><circle cx="20" cy="35.5" r="2.4" fill="${INK}"/>
     <rect x="0.8" y="3" width="38.4" height="7" rx="1.5" fill="${BLOOD}" stroke="${INK}" stroke-width="1.2"/><path d="M38,26 h6 v-8" stroke="#d99a34" stroke-width="2.4" fill="none"/><circle cx="44" cy="16" r="3" fill="${RED}"/>`;

const spring = () => // 40 x 48: and the jack
    `<path d="M12,48 l16,-3 l-16,-3 l16,-3 l-16,-3" fill="none" stroke="#b9c4cc" stroke-width="2.4" transform="translate(0 -2)"/><path d="M12,48 l16,-3 l-16,-3" fill="none" stroke="#b9c4cc" stroke-width="2.4"/>
     <g transform="translate(1.2 -6) scale(.94 .92)"><path d="M10,18 C2,6 -2,14 4,26 M30,18 C38,6 42,14 36,26" fill="none" stroke="${INK}" stroke-width="8" stroke-linecap="round"/><path d="M10,18 C2,6 -2,14 4,26" fill="none" stroke="#6a2aa0" stroke-width="5.4" stroke-linecap="round"/><path d="M30,18 C38,6 42,14 36,26" fill="none" stroke="#2f8a3a" stroke-width="5.4" stroke-linecap="round"/><circle cx="4" cy="27" r="3" fill="${GOLD}" stroke="${INK}"/><circle cx="36" cy="27" r="3" fill="${GOLD}" stroke="${INK}"/>
     <path d="M8,30 C8,14 32,14 32,30 C32,42 26,47 20,47 C14,47 8,42 8,30 Z" fill="#e9f3d0" stroke="${INK}" stroke-width="1.2"/><path d="M8,24 C10,12 30,12 32,24 C26,19 14,19 8,24 Z" fill="#6a2aa0" stroke="${INK}" stroke-width="1"/>
     <circle cx="14.4" cy="28.6" r="4.4" fill="${INK}"/><circle cx="25.6" cy="28.6" r="4.4" fill="${INK}"/><circle cx="14.4" cy="28.6" r="2" fill="${POISON}"/><circle cx="25.6" cy="28.6" r="2" fill="${POISON}"/><circle cx="20" cy="33" r="2.6" fill="${RED}" stroke="${INK}" stroke-width=".7"/>
     <path d="M10,35 C15,40 25,40 30,35 C29,44 24,46.5 20,46.5 C16,46.5 11,44 10,35 Z" fill="#5c0812" stroke="${INK}" stroke-width=".8"/><path d="M12,37.4 l2,3.4 l2,-2.2 l2,3.4 l2,-2.8 l2,2.8 l2,-3.4 l2,2.2 l2,-3.4 C24,40.4 16,40.4 12,37.4 Z" fill="#fffbe8"/></g>`;

const acrobat = () => // 60 x 130: hanging by the knees from a bar at y = 26
    `<path d="M2,24 H58" stroke="${INK}" stroke-width="7" stroke-linecap="round"/><path d="M2,24 H58" stroke="#d99a34" stroke-width="4" stroke-linecap="round"/>
     <g fill="none" stroke-linecap="round" stroke-linejoin="round"><path d="M23,54 L20,24 L11,33 M37,54 L40,24 L49,33" stroke="${INK}" stroke-width="8"/><path d="M23,54 L20,24 L11,33 M37,54 L40,24 L49,33" stroke="${BONE}" stroke-width="4.4"/>
     <path d="M22,80 L13,100 L17,122 M38,80 L47,100 L43,122" stroke="${INK}" stroke-width="7.6"/><path d="M22,80 L13,100 L17,122 M38,80 L47,100 L43,122" stroke="${BONE}" stroke-width="4"/></g>
     <path d="M20,48 H40 L43,60 L38,58 L40,82 H20 L22,58 L17,60 Z" fill="${RED}" stroke="${INK}" stroke-width="2" stroke-linejoin="round"/><path d="M24,62 h12 M23.5,68 h13 M23,74 h14" stroke="${BONE}" stroke-width="2.6"/>
     <g transform="translate(30 96)"><path d="M-12,-4 C-12,-18 12,-18 12,-4 C13,8 9,15 0,15 C-9,15 -13,8 -12,-4 Z" fill="${BONE}" stroke="${INK}" stroke-width="2"/><g transform="rotate(180)"><ellipse cx="-5" cy="-1" rx="3.7" ry="4.6" fill="${INK}"/><ellipse cx="5" cy="-1" rx="3.7" ry="4.6" fill="${INK}"/><circle cx="-5" cy="-1" r="1.7" fill="${RED}"/><circle cx="5" cy="-1" r="1.7" fill="${RED}"/><path d="M0,3 l-2,4 h4 Z" fill="${INK}"/><path d="M-7,10 H7" stroke="${INK}" stroke-width="3.4"/><path d="M-6,10 H6" stroke="${BONE}" stroke-width="2.2" stroke-dasharray="1.6 1"/></g></g>
     <path d="M12,121 l-3,7 M17,122 v8 M21,121 l3,7 M48,121 l3,7 M43,122 v8 M39,121 l-3,7" stroke="${INK}" stroke-width="4.4" stroke-linecap="round"/><path d="M12,121 l-3,6 M17,122 v6 M21,121 l3,6 M48,121 l3,6 M43,122 v6 M39,121 l-3,6" stroke="${BONE}" stroke-width="2.4" stroke-linecap="round"/>`;

/** 80 x 200, standing on the ground: goats jump through between 32 and 162 above it. [near] is the half in front of the goat. */
const hoop = near => {
    const ring = (rx, ry, c, w, dash = '') => `<path d="${near ? `M40,${103 - ry} A${rx},${ry} 0 0 1 40,${103 + ry}` : `M40,${103 - ry} A${rx},${ry} 0 0 0 40,${103 + ry}`}" fill="none" stroke="${c}" stroke-width="${w}" ${dash}/>`;
    const side = near ? 1 : -1;
    const fires = times(6, i => { const a = Math.PI * (i + 0.5) / 6 - Math.PI / 2; return flame(40 + side * Math.cos(a) * 21, 103 + Math.sin(a) * 72 + 7, 0.36 + 0.08 * (i % 2)); });
    const stand = near ? '' : `<path d="M34,176 h12 v12 h10 l4,12 H20 l4,-12 h10 Z" fill="${BLOOD}" stroke="${INK}" stroke-width="2"/><path d="M24,194 h32" stroke="${GOLD}" stroke-width="3"/>`;
    return stand + ring(20, 71, INK, 11) + ring(20, 71, near ? '#d3182f' : '#7a0d1c', 7) + ring(20, 71, GOLD, 7, 'stroke-dasharray="9 13"') + fires + (near ? flame(40, 42, 0.62) : '');
};

/** 110 x 150, on the end of a pole. Goats slide under it. */
const blade = () => {
    const steel = 'M55,46 C50,66 34,74 2,58 C4,104 26,143 55,148 C84,143 106,104 108,58 C76,74 60,66 55,46 Z';
    const blood = 'M10,96 C14,104 17,101 20,107 C22,114 25,108 28,113 C30,124 34,117 38,121 C40,133 45,125 49,126 C52,139 57,127 61,126 C65,131 69,123 73,120 C76,126 80,116 83,111 C87,114 91,105 94,102 C97,103 99,98 101,94 L108,150 H2 Z';
    return `<defs><linearGradient id="steel" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#f3fbff"/><stop offset=".45" stop-color="#8fa3b8"/><stop offset="1" stop-color="#3b4458"/></linearGradient><clipPath id="edge"><path d="${steel}"/></clipPath></defs>
      <path d="M49,0 H61 V60 H49 Z" fill="#4a3b2a" stroke="${INK}" stroke-width="2.4"/><path d="M52,0 V56" stroke="#a07a48" stroke-width="2.4"/>${[8, 28].map(y => `<path d="M47,${y} h16 v7 h-16 Z" fill="${GOLD}" stroke="${INK}" stroke-width="2"/>`).join('')}
      <path d="${steel}" fill="url(#steel)"/>
      <g clip-path="url(#edge)"><path d="M2,58 C4,104 26,143 55,148 C84,143 106,104 108,58" fill="none" stroke="#f6fdff" stroke-width="16"/><path d="${blood}" fill="${RED}"/><path d="M14,110 C24,130 38,140 55,143" fill="none" stroke="#ff8a8a" stroke-width="2" stroke-linecap="round"/></g>
      <path d="${steel}" fill="none" stroke="${INK}" stroke-width="3.4" stroke-linejoin="round"/>
      <path d="M30,78 L51,88 C47,97 34,94 30,78 Z M80,78 L59,88 C63,97 76,94 80,78 Z" fill="${INK}"/><circle cx="42" cy="88" r="2.4" fill="${RED}"/><circle cx="68" cy="88" r="2.4" fill="${RED}"/>
      <path d="M30,97 C42,107 68,107 80,97 C76,114 66,120 55,120 C44,120 34,114 30,97 Z" fill="${INK}"/><path d="M33.5,101 l4.5,6.4 l4,-3.4 l4.4,6.6 l4.4,-5 l4.2,5.6 l4.2,-5.6 l4.4,5 l4.4,-6.6 l4,3.4 l4.5,-6.4 C65,107.6 45,107.6 33.5,101 Z" fill="#fff6d8"/>
      <path d="M43,42 H67 L70,56 L55,66 L40,56 Z" fill="${BLOOD}" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/><circle cx="55" cy="52" r="4.6" fill="${GOLD}" stroke="${INK}" stroke-width="1.8"/>`;
};

const weight = () => // 52 x 52, rolling
    `<defs><radialGradient id="iron" cx=".36" cy=".3" r=".8"><stop offset="0" stop-color="#8b8494"/><stop offset=".5" stop-color="#3a3440"/><stop offset="1" stop-color="#141017"/></radialGradient></defs>
     <circle cx="26" cy="26" r="25" fill="url(#iron)" stroke="${INK}" stroke-width="1.6"/><circle cx="26" cy="26" r="19.5" fill="none" stroke="#1b161f" stroke-width="2"/><circle cx="26" cy="26" r="18.4" fill="none" stroke="#7a7284" stroke-width=".8"/>
     <text x="26" y="33" font-family="Rye" font-size="14" text-anchor="middle" fill="${GOLD}">666</text><text x="26" y="41" font-family="Rye" font-size="6.5" text-anchor="middle" fill="${GOLD}">LBS</text><path d="M13,12 l10,5 l-9,3.5 Z M39,12 l-10,5 l9,3.5 Z" fill="${RED}"/>`;

const ticket = () => // 44 x 28
    `<path d="M2,2 H42 V9 A5,5 0 0 0 42,19 V26 H2 V19 A5,5 0 0 0 2,9 Z" fill="${GOLD}" stroke="${INK}" stroke-width="2"/><path d="M9,5.5 H35 V22.5 H9 Z" fill="none" stroke="#8a4a12" stroke-width="1.4"/><path d="M22,7 l2,4.6 l5,.4 l-3.8,3.3 l1.2,4.9 l-4.4,-2.7 l-4.4,2.7 l1.2,-4.9 l-3.8,-3.3 l5,-.4 Z" fill="${BLOOD}"/>`;

// ---- The strongman, 190 x 230 ----

function strongman(throwing) {
    const skin = '#d99a72', shade = '#a8603f';
    const arms = throwing
        ? limb([[128, 98], [160, 112], [168, 150]], 21, skin) + limb([[62, 98], [30, 122], [16, 162]], 21, skin) + `<circle cx="14" cy="168" r="12" fill="${skin}" stroke="${INK}" stroke-width="3"/>`
        : limb([[128, 96], [156, 76], [130, 34]], 21, skin) + limb([[62, 96], [34, 76], [60, 34]], 21, skin);
    const load = throwing ? '' : `<path d="M28,28 H162" stroke="${INK}" stroke-width="10"/><path d="M28,28 H162" stroke="#8b8494" stroke-width="5"/>${[27, 163].map(x => `<circle cx="${x}" cy="28" r="24" fill="#2b2631" stroke="${INK}" stroke-width="3"/><circle cx="${x}" cy="28" r="17" fill="none" stroke="#7a7284" stroke-width="1.5"/><text x="${x}" y="33" font-family="Rye" font-size="15" text-anchor="middle" fill="${GOLD}">666</text>`).join('')}${[60, 130].map(x => `<rect x="${x - 10}" y="18" width="20" height="20" rx="8" fill="${skin}" stroke="${INK}" stroke-width="3"/>`).join('')}`;
    const spots = [[74, 122], [92, 134], [112, 124], [84, 148], [104, 152], [122, 142], [70, 138], [96, 116]];
    return `<path d="M72,166 L62,222 H88 L95,184 L102,222 H128 L118,166 Z" fill="${skin}" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/><path d="M58,208 h32 v20 h-38 q0,-10 6,-20 Z M100,208 h32 q6,10 6,20 h-38 Z" fill="${INK}"/><path d="M60,212 h28 M102,212 h28" stroke="${GOLD}" stroke-width="2.5"/>
      ${arms}<path d="M54,92 C60,78 130,78 136,92 C142,118 128,140 124,172 H66 C62,140 48,118 54,92 Z" fill="${skin}" stroke="${INK}" stroke-width="3"/>
      <path d="M72,84 C74,112 60,116 60,120 C64,140 64,158 65,176 C80,186 110,186 125,176 C126,158 126,140 130,120 C130,116 116,112 118,84 L108,84 C110,108 80,108 82,84 Z" fill="#d9942a" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>${spots.map(([x, y]) => `<circle cx="${x}" cy="${y}" r="4" fill="#4a2008"/><circle cx="${x + 0.6}" cy="${y + 0.6}" r="1.7" fill="#b06a1a"/>`).join('')}
      <path d="M62,160 H128 V172 H62 Z" fill="${INK}"/><circle cx="95" cy="166" r="8" fill="${GOLD}" stroke="${INK}" stroke-width="2"/>
      <path d="M72,56 C70,32 120,32 118,56 C120,74 112,88 95,88 C78,88 70,74 72,56 Z" fill="${skin}" stroke="${INK}" stroke-width="3"/><path d="M79,40 C86,34 104,34 111,40" stroke="#fff" stroke-width="3" opacity=".35" fill="none"/>
      <path d="M76,52 L92,59 M114,52 L98,59" stroke="${INK}" stroke-width="5" stroke-linecap="round"/><ellipse cx="85" cy="62" rx="5" ry="4" fill="#fff6dc"/><ellipse cx="105" cy="62" rx="5" ry="4" fill="#fff6dc"/><circle cx="84" cy="62.5" r="2.2" fill="${RED}"/><circle cx="104" cy="62.5" r="2.2" fill="${RED}"/>
      <path d="M95,70 C88,66 78,70 74,78 C70,84 62,82 61,75 C57,86 70,93 80,87 C88,84 92,80 95,77 C98,80 102,84 110,87 C120,93 133,86 129,75 C128,82 120,84 116,78 C112,70 102,66 95,70 Z" fill="${INK}"/><path d="M86,82 h18 l-3,4 l-3,-2 l-3,3 l-3,-3 l-3,2 Z" fill="${BONE}"/><path d="M74,96 l6,6 M118,96 l-6,6" stroke="${shade}" stroke-width="3" stroke-linecap="round"/>${load}`;
}

// ---- The curtain between two acts: the left half, 300 x 600 ----

const curtain = () => `<defs><linearGradient id="hang" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity=".7"/><stop offset=".35" stop-color="#000" stop-opacity=".1"/><stop offset="1" stop-color="#000" stop-opacity=".35"/></linearGradient>
    <linearGradient id="fold" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#3a0409"/><stop offset=".35" stop-color="#c0142a"/><stop offset=".6" stop-color="#8e0d1e"/><stop offset="1" stop-color="#2a0307"/></linearGradient></defs>
    ${times(10, i => `<rect x="${i * 30}" width="30.5" height="600" fill="url(#fold)"/>`)}<rect width="300" height="600" fill="url(#hang)"/>
    <rect y="560" width="300" height="12" fill="#d99a34"/><rect y="560" width="300" height="2" fill="#ffe3a0"/>${times(38, i => `<path d="M${i * 8 + 4},572 v24" stroke="${i % 2 ? '#a8702a' : '#ffc247'}" stroke-width="5"/>`)}<rect x="288" width="12" height="600" fill="#d99a34"/><rect x="288" width="2" height="600" fill="#ffe3a0"/>`;

// ---- The goat ----

// [near colour, far colour] of each piece. `hat` and `extra` are drawn on the head and the coat.
const COSTUMES = {
    goat: { coat: ['#ea2438', '#9b0f20'], sleeve: [RED, '#7a0d1c'], trousers: ['#241c2c', '#17111d'], stripe: [BONE, '#85765f'], trim: GOLD, hat: 'top' },
    goat_jester: { coat: ['#8a3fd0', '#43186e'], sleeve: ['#2f9a42', '#1a5526'], trousers: ['#2f9a42', '#1a5526'], stripe: [GOLD, '#9a6c20'], trim: GOLD, hat: 'jester' },
    goat_clown: { coat: ['#ffc233', '#d06a12'], sleeve: ['#ff7a1a', '#9a3f08'], trousers: ['#2a62c8', '#173a7c'], stripe: ['#ff5a4a', '#8a2a22'], trim: '#ff5a4a', hat: 'cone', extra: 'dots' },
    goat_bones: { coat: ['#2f2a38', '#120f17'], sleeve: ['#1d1924', '#100d14'], trousers: ['#1d1924', '#100d14'], stripe: [BONE, '#a8987f'], trim: BONE, hat: 'bowler', extra: 'ribs' },
    goat_fortune: { coat: ['#1fb5a8', '#0b4f58'], sleeve: ['#8a2a86', '#4a1448'], trousers: ['#8a2a86', '#4a1448'], stripe: [GOLD, '#9a6c20'], trim: GOLD, hat: 'turban', extra: 'stars' },
    goat_king: { coat: ['#fff0c0', '#c08a2a'], sleeve: ['#8e0d1e', '#4c060f'], trousers: ['#8e0d1e', '#4c060f'], stripe: [GOLD, '#9a6c20'], trim: '#ffdf6a', hat: 'crown', extra: 'ermine' },
};
let LOOK = COSTUMES.goat;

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
    const tilt = angle > 70 ? angle : Math.max(-70, Math.min(25, angle * 0.9)); // toes up when the leg points ahead
    return limb([k, a], 7, pale) + limb([hip, k, cuff], 12, LOOK.trousers[near ? 0 : 1]) +
        line([side(hip, thigh), side(k, (thigh + angle) / 2), side(cuff, angle)], 2.6, LOOK.stripe[near ? 0 : 1]) +
        `<g transform="translate(${pt(a)}) rotate(${-tilt})"><path d="M-6,-3 L6,-3 L12,8 L2,8 L1,4 L-1,8 L-7,8 Z" fill="${near ? '#4a2a2a' : '#2f1a1c'}" stroke="${INK}" stroke-width="2.5" stroke-linejoin="round"/></g>`;
}

function arm(shoulder, upper, bend, near) {
    const e = go(shoulder, upper, 17), h = go(e, upper + bend, 15), cuff = go(e, upper + bend, 9);
    return limb([e, h], 6, near ? '#fff6e0' : '#b5a68c') + limb([shoulder, e, go(e, upper + bend, 6)], 11, LOOK.sleeve[near ? 0 : 1]) +
        line([go(cuff, upper + bend + 90, 4.5), go(cuff, upper + bend - 90, 4.5)], 3, near ? LOOK.trim : '#9a6c20') +
        `<circle cx="${h[0]}" cy="${h[1]}" r="5" fill="${near ? '#fff6e0' : '#b5a68c'}" stroke="${INK}" stroke-width="2"/>`;
}

const HATS = {
    top: `
    <path d="M-13,-22 L-15,-49 C-6,-53 10,-53 17,-49 L14,-22 Z" fill="url(#felt)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-13.4,-30 L-13,-22 L14,-22 L14.8,-30 C6,-27.5 -6,-27.5 -13.4,-30 Z" fill="${RED}"/>
    <path d="M-24,-21 C-10,-15 14,-15 26,-21 C26,-26 20,-24 14,-23 C4,-21 -4,-21 -13,-23 C-18,-24 -24,-26 -24,-21 Z" fill="#2c2233" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-10,-46 L-9,-33" stroke="#6d5b7a" stroke-width="2.6" stroke-linecap="round"/>`,
    jester: `<path d="M-17,-20 C-20,-44 -40,-52 -46,-34 C-34,-40 -28,-30 -24,-18 Z" fill="#2f9a42" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M14,-22 C20,-46 42,-50 44,-30 C34,-38 26,-28 20,-18 Z" fill="${GOLD}" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-20,-18 C-14,-48 -8,-58 6,-62 C2,-50 14,-42 20,-18 Z" fill="#8a3fd0" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-22,-21 C-10,-14 12,-14 23,-21 L21,-14 C10,-8 -10,-8 -20,-14 Z" fill="${RED}" stroke="${INK}" stroke-width="2.4" stroke-linejoin="round"/>
    ${[[-46, -32], [44, -28], [7, -62]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="5" fill="${GOLD}" stroke="${INK}" stroke-width="2"/>`).join('')}`,
    cone: `<path d="M-15,-20 L4,-66 L17,-20 C8,-15 -6,-15 -15,-20 Z" fill="#2a62c8" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M-9,-34 L10,-44 M-13,-22 L14,-33" stroke="${GOLD}" stroke-width="5"/><circle cx="4" cy="-65" r="7" fill="#ff5a4a" stroke="${INK}" stroke-width="2.4"/>
    <path d="M-24,-16 C-34,-22 -30,-34 -20,-30 C-18,-26 -18,-22 -18,-16 Z M20,-16 C32,-20 32,-32 20,-31 C18,-26 18,-22 18,-16 Z" fill="#ff7a1a" stroke="${INK}" stroke-width="2.4"/>`,
    bowler: `<path d="M-17,-20 C-20,-50 20,-50 17,-20 Z" fill="url(#felt)" stroke="${INK}" stroke-width="3"/><path d="M-17.6,-28 C-6,-24 6,-24 17.6,-28 L17,-20 H-17 Z" fill="${BONE}"/>
    <path d="M-27,-20 C-26,-27 -20,-22 -14,-20 C-4,-17 6,-17 14,-20 C20,-22 26,-27 27,-20 C16,-12 -16,-12 -27,-20 Z" fill="#2c2233" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/><path d="M-9,-38 q3,-4 7,-4" stroke="#6d5b7a" stroke-width="2.6" stroke-linecap="round" fill="none"/>`,
    turban: `<path d="M8,-40 C14,-62 28,-62 24,-46 C22,-40 14,-38 8,-34 Z" fill="${RED}" stroke="${INK}" stroke-width="2.4"/><path d="M-22,-16 C-30,-46 30,-50 23,-16 C10,-9 -10,-9 -22,-16 Z" fill="#1fb5a8" stroke="${INK}" stroke-width="3"/>
    <path d="M-21,-26 C-6,-14 14,-22 22,-32 M-16,-37 C-4,-24 12,-30 17,-40" stroke="#0b4f58" stroke-width="3" fill="none"/><circle cx="7" cy="-30" r="5.5" fill="${POISON}" stroke="${GOLD}" stroke-width="2.6"/>`,
    crown: `<path d="M-19,-18 L-24,-50 L-11,-36 L-2,-58 L8,-36 L22,-50 L18,-18 C8,-13 -8,-13 -19,-18 Z" fill="#ffc93a" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/><path d="M-20,-24 C-8,-19 8,-19 19,-24 L18,-17 C8,-12 -8,-12 -19,-17 Z" fill="${RED}" stroke="${INK}" stroke-width="1.6"/>
    ${[[-24, -50], [-2, -58], [22, -50]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="4" fill="${RED}" stroke="${INK}" stroke-width="1.8"/>`).join('')}<path d="M-1,-36 l4,6 l-4,6 l-4,-6 Z" fill="${POISON}" stroke="${INK}" stroke-width="1.2"/>`,
};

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
  <g transform="rotate(-9)">${HATS[LOOK.hat]}</g>
  <path d="M-9,-14 C-14,-34 -32,-42 -48,-32 C-52,-28 -48,-24 -44,-27 C-34,-31 -25,-24 -21,-9 Z" fill="url(#horn)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>
  <path d="M-13,-24 L-21,-18 M-21,-32 L-27,-25 M-32,-35 L-34,-29" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/>
</g>`;

const goatDefs = () => `<defs>
  <linearGradient id="fur" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff8e6"/><stop offset="1" stop-color="#cdb994"/></linearGradient>
  <linearGradient id="horn" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#e8d2a0"/><stop offset="1" stop-color="#7a4a2a"/></linearGradient>
  <linearGradient id="felt" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#4a3b57"/><stop offset="1" stop-color="#1b1422"/></linearGradient>
  <linearGradient id="coat" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${LOOK.coat[0]}"/><stop offset="1" stop-color="${LOOK.coat[1]}"/></linearGradient></defs>`;

const mix = ([a, b]) => '#' + [1, 3, 5].map(i => Math.round((parseInt(a.slice(i, i + 2), 16) + parseInt(b.slice(i, i + 2), 16)) / 2).toString(16).padStart(2, '0')).join('');

/** Decoration on the coat, between the neck and the hip. */
function extra([nx, ny], [hx, hy]) {
    const at = (t, side) => [nx + (hx - nx) * t + side, ny + (hy - ny) * t];
    const spots = (list, f) => list.map(([t, side]) => f(...at(t, side))).join('');
    switch (LOOK.extra) {
        case 'dots': return spots([[0.3, -7], [0.62, -3], [0.9, -8], [0.5, -10]], (x, y) => `<circle cx="${x}" cy="${y}" r="2.7" fill="#2a62c8"/>`);
        case 'ribs': return times(4, i => { const [x, y] = at(0.24 + i * 0.2, 0); return line([[x - 10, y + 2], [x - 3, y - 1], [x + 7, y + 2]], 2.6, BONE); }) + line([at(0.12, -2), at(0.95, -2)], 2.6, BONE);
        case 'stars': return spots([[0.3, -6], [0.62, -8], [0.88, -3]], (x, y) => `<path d="M${x},${y - 4} l1.2,2.8 l2.8,1.2 l-2.8,1.2 l-1.2,2.8 l-1.2,-2.8 l-2.8,-1.2 l2.8,-1.2 Z" fill="${GOLD}"/>`);
        case 'ermine': return line([at(0.02, -11), at(0.1, 8)], 8, '#fff') + spots([[0.03, -8], [0.06, 0], [0.09, 7]], (x, y) => `<circle cx="${x}" cy="${y}" r="1.5" fill="${INK}"/>`);
        default: return '';
    }
}

/** [back] is how far it lies back, in degrees. Then it sits on the floor, with its legs ahead. */
function goat({ near, far, nearArm, farArm, lift = 0, wind, lean = 10, tilt = 4, back = 0 }) {
    const lowest = Math.max(...[near, far].map(([t, k]) => legPoints([62, 0], t, k).a[1] + 8));
    const hip = back ? [92, FLOOR - 13] : [62, FLOOR - lift - lowest], neck = go(hip, 180 - lean, 36), shoulder = go(hip, 180 - lean, 30);
    const [hx, hy] = hip, [nx, ny] = neck;
    const tails = d => `<path d="M${hx - 9},${hy - 8} C${hx - 16},${hy + 2} ${hx - 24 - d},${hy + 8} ${hx - 36 - d},${hy + 14 - d * 0.6} L${hx - 25 - d},${hy + 18 - d * 0.4} L${hx - 24 - d * 0.7},${hy + 25 - d * 0.5} C${hx - 10},${hy + 20} ${hx},${hy + 12} ${hx + 4},${hy} Z" fill="${d > 9 ? mix(LOOK.coat) : LOOK.coat[1]}" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>`;
    const body = part => back ? `<g transform="rotate(${-back} ${pt(hip)})">${part}</g>` : part;
    const drag = part => back ? `<g transform="rotate(26 ${pt(hip)})">${part}</g>` : part;
    return body(arm(shoulder, ...farArm, false)) + leg([hx + 2, hy], far, false) + drag(tails(wind * 0.5)) + leg([hx - 1, hy], near, true) + drag(tails(wind)) + body(
        `<path d="M${hx - 11},${hy + 3} L${nx - 13},${ny + 5} C${nx - 8},${ny - 5} ${nx + 9},${ny - 5} ${nx + 13},${ny + 6} L${hx + 12},${hy + 3} Z" fill="url(#coat)" stroke="${INK}" stroke-width="3" stroke-linejoin="round"/>` +
        `<path d="M${nx + 4},${ny + 1} L${hx + 4},${hy + 1} L${hx + 11},${hy + 1} L${nx + 12},${ny + 5} Z" fill="#fff6e0"/><path d="M${nx + 4},${ny + 1} L${hx + 4},${hy + 1}" stroke="${LOOK.trim}" stroke-width="2.6"/>` + extra(neck, hip) +
        times(3, i => `<circle cx="${nx + 9.5 - i * 1.6}" cy="${ny + 13 + i * 8}" r="1.7" fill="${INK}"/>`) +
        `<g transform="translate(${nx + 9},${ny - 13})">${head(wind, tilt)}</g>` + arm([shoulder[0] - 2, shoulder[1] + 1], ...nearArm, true));
}

const running = i => {
    const swing = Math.cos(i / 8 * 2 * Math.PI), bounce = Math.sin(i / 8 * 4 * Math.PI);
    return goat({ near: STRIDE[i], far: STRIDE[(i + 4) % 8], nearArm: [-12 - 42 * swing, 88], farArm: [-12 + 42 * swing, 88], lift: LIFT[i], wind: 10 + 3 * bounce, tilt: 4 + 2 * bounce });
};
const jumping = () => goat({ near: [66, 92], far: [-14, 74], nearArm: [-70, 70], farArm: [78, 62], lift: 7, wind: 3, lean: 16, tilt: -8 });
/** A little smaller, or the horns would not fit. */
const sliding = () => `<g transform="translate(5.5 ${FLOOR * 0.08}) scale(.92)">${goat({ near: [86, 4], far: [118, 62], nearArm: [-116, -34], farArm: [42, 46], wind: 0, lean: 0, tilt: 26, back: 70 })}</g>`;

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
/** All the goat's pictures side by side, in one costume. */
const strip = () => goatDefs() + [...Array(8).keys()].map(running).concat(jumping(), sliding()).map((f, i) => `<svg x="${i * W}" width="${W}" height="${H}">${f}</svg>`).join('');

const PICTURES = {
    sky: svg(1024, 1024, 1, sky()),
    moon: svg(300, 300, 2, moon()),
    fair_far: svg(1440, 260, 1.5, farFair()),
    fair_near: svg(1152, 176, 2, nearFair()),
    // Act 2: Hall of Mirrors
    sky_mirrors: svg(1024, 1024, 1, sky(['#03030c', '#0e0a26', '#2c1452', '#5a2a80'], [0.2, 0.32, 0.62])),
    moon_mirrors: svg(300, 300, 2, moon({ face: ['#eafcff', '#86c9e6', '#3a3f9a'], cracked: true })),
    fair_far_mirrors: svg(1440, 260, 1.5, farFair('#150a2a', '#1d0f38', ['#7fe9ff', '#ff7ae0'])),
    fair_near_mirrors: svg(1152, 176, 2, nearMirrors()),
    // Act 3: Ghost Train
    sky_ghosts: svg(1024, 1024, 1, sky(['#020504', '#06130e', '#0f2c1f', '#2c5a34'], [0.42, 0.62, 0.36])),
    moon_ghosts: svg(300, 300, 2, moon({ face: ['#f4ffd8', '#a6cf7a', '#2f5a3a'] })),
    fair_far_ghosts: svg(1440, 260, 1.5, farFair('#0b1c14', '#10271c', ['#c8ff6a', '#7affb0'])),
    fair_near_ghosts: svg(1152, 176, 2, nearGhosts()),
    // Act 4: Strongman
    sky_strongman: svg(1024, 1024, 1, sky(['#0a0403', '#2a0f06', '#7a2c0a', '#e07a1c'], [0.95, 0.42, 0.12])),
    moon_strongman: svg(300, 300, 2, moon({ face: ['#fff3b8', '#ffb23c', '#c2401a'] })),
    fair_far_strongman: svg(1440, 260, 1.5, farFair('#331206', '#401808', ['#ffd24a', '#ffb04a'])),
    fair_near_strongman: svg(1152, 176, 2, nearStrength()),
    // Act 5: Under the Big Top
    sky_big_top: svg(1024, 1024, 1, insideTent()),
    fair_far_big_top: svg(1440, 260, 1.5, farRigging()),
    fair_near_big_top: svg(1152, 176, 2, nearStands()),
    // Act 6: The Ringmaster
    sky_ringmaster: svg(1024, 1024, 1, sky(['#0c0002', '#3a0206', '#a30f12', '#ff5a1a'], [1, 0.25, 0.05])),
    moon_ringmaster: svg(300, 300, 2, moon({ face: ['#ffd9b0', '#ff5a3a', '#7a0410'], ringmaster: true })),
    moon_hat: svg(300, 170, 2, giantHat()),
    fair_far_ringmaster: svg(1440, 260, 1.5, farFair('#2a0205', '#380408', ['#ff5a1a', '#ffd24a'])),
    fair_near_ringmaster: svg(1152, 176, 2, nearFair(['#8a6a4a', '#4a060e', '#2a0614'], true)),
    stage: svg(960, 229, 2, stage()),
    block_low: svg(40, 52, 6, mimic()),
    block_tall: svg(40, 78, 6, jack()),
    block_tomb: svg(40, 52, 6, tomb()),
    block_shard: svg(40, 52, 6, shard()),
    block_pedestal: svg(40, 52, 6, pedestal()),
    jack_box: svg(48, 46, 6, crank()),
    jack: svg(40, 48, 6, spring()),
    trapeze: svg(60, 130, 4, acrobat()),
    blade: svg(110, 150, 4, blade()),
    hoop_far: svg(80, 200, 4, hoop(false)),
    hoop_near: svg(80, 200, 4, hoop(true)),
    weight: svg(52, 52, 5, weight()),
    ticket: svg(44, 28, 5, ticket()),
    strongman: svg(380, 230, 3, `<svg width="190" height="230">${strongman(false)}</svg><svg x="190" width="190" height="230">${strongman(true)}</svg>`),
    curtain: svg(300, 600, 1.5, curtain()),
    ...Object.fromEntries(Object.entries(COSTUMES).flatMap(([name, look]) => {
        LOOK = look;
        return [[name, svg(W * 10, H, 2, strip())], [name.replace('goat', 'goat_menu'), svg(W, H, 3, goatDefs() + jumping())]];
    })),
    logo: svg(720, 400, 1.5, sign()),
};

(async () => {
    const [folder, ...only] = process.argv.slice(2);
    const browser = await chromium.launch();
    const jobs = Object.entries(PICTURES).filter(([name]) => !only.length || only.includes(name));
    await Promise.all([1, 2, 3, 4].map(async () => {
        const page = await browser.newPage({ viewport: { width: 3000, height: 1300 } });
        for (let job; (job = jobs.shift());) {
            const [name, picture] = job;
            await page.setContent(`<style>@font-face{font-family:Rye;src:url(data:font/ttf;base64,${FONT})}body{margin:0}</style>${picture.replace('<svg', '<svg id="all" style="display:block"')}`);
            await page.evaluate(() => document.fonts.load('20px Rye'));
            await page.locator('#all').screenshot({ path: path.join(folder, `${name}.png`), omitBackground: true });
        }
    }));
    await browser.close();
})();
