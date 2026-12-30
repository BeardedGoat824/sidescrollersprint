// Tries the leaderboard's safety rules on Google's practice copy of Firebase, on this computer:
//     npx firebase-tools@14 emulators:exec --project demo-goat --only auth,database "node test-rules.js"
const DB = 'http://127.0.0.1:9000', NS = 'ns=demo-goat-default-rtdb';
const NOW = { '.sv': 'timestamp' };

const signUp = async () => (await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=any', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{"returnSecureToken":true}',
})).json();
const send = async (method, path, who, body) => (await fetch(`${DB}/${path}.json?${NS}${who ? `&auth=${who.idToken}` : ''}`, { method, body: body && JSON.stringify(body) })).status;
/** As the owner of the database, whom the rules don't apply to. */
const plant = (path, body) => fetch(`${DB}/${path}.json?${NS}`, { method: 'PUT', headers: { Authorization: 'Bearer owner' }, body: JSON.stringify(body) });

(async () => {
    const goat = await signUp(), wolf = await signUp();
    const entry = (name, score, who, more) => ({ name, score, timestamp: NOW, uid: who.localId, ...more });
    await plant('scores/OLDIE', { name: 'OLDIE', score: 30, timestamp: 1 });
    let failed = 0;
    const check = async (what, allowed, answer) => {
        const ok = (await answer) === 200;
        if (ok !== allowed) failed++;
        console.log(`${ok === allowed ? 'ok  ' : 'FAIL'} ${allowed ? 'allowed' : 'refused'}: ${what}`);
    };
    await check('a first score', true, send('PUT', 'carnival/GOAT', goat, entry('GOAT', 10, goat)));
    await check('a better one', true, send('PUT', 'carnival/GOAT', goat, entry('GOAT', 25, goat)));
    await check('a worse one', false, send('PUT', 'carnival/GOAT', goat, entry('GOAT', 5, goat)));
    await check('a score under somebody else\'s name', false, send('PUT', 'carnival/GOAT', wolf, entry('GOAT', 99, wolf)));
    await check('pretending to be the owner', false, send('PUT', 'carnival/GOAT', wolf, entry('GOAT', 99, goat)));
    await check('deleting somebody\'s score', false, send('DELETE', 'carnival/GOAT', wolf));
    await check('deleting your own', false, send('DELETE', 'carnival/GOAT', goat));
    await check('wiping the whole board', false, send('DELETE', 'carnival', wolf));
    await check('replacing the whole board', false, send('PUT', 'carnival', wolf, { WOLF: entry('WOLF', 1, wolf) }));
    await check('writing without an ID', false, send('PUT', 'carnival/NOBODY', null, { name: 'NOBODY', score: 5, timestamp: NOW }));
    await check('a name that is shown as another one', false, send('PUT', 'carnival/WOLF', wolf, entry('GOAT', 50, wolf)));
    await check('a very long name', false, send('PUT', 'carnival/WOLFWOLFWOLFWOLF', wolf, entry('WOLFWOLFWOLFWOLF', 50, wolf)));
    for (const [what, name] of Object.entries({
        'a space behind it': 'GOAT ', 'a space before it': ' GOAT', 'two spaces': 'BIG  GOAT', 'small letters': 'Goat', 'an invisible letter': 'GOAT\u200b',
        'a Russian letter that looks the same': 'GO\u0410T', 'a line break': 'GOAT\n', 'nothing but a space': ' ', 'the name of players without one': 'ANON',
    })) await check(`a name with ${what}`, false, send('PUT', `carnival/${encodeURIComponent(name)}`, wolf, entry(name, 50, wolf)));
    for (const name of ["O'GOAT & CO!", 'A_B-C+D*E?', '007', 'X']) await check(`the name ${name}`, true, send('PUT', `carnival/${encodeURIComponent(name)}`, wolf, entry(name, 50, wolf)));
    await plant('carnival/NOBODYS', { name: 'NOBODYS', score: 5, timestamp: 1 });
    await check('taking over a score without an owner', false, send('PUT', 'carnival/NOBODYS', wolf, entry('NOBODYS', 9, wolf)));
    await check('an impossible score', false, send('PUT', 'carnival/WOLF', wolf, entry('WOLF', 999999, wolf)));
    await check('half a point', false, send('PUT', 'carnival/WOLF', wolf, entry('WOLF', 10.5, wolf)));
    await check('text as a score', false, send('PUT', 'carnival/WOLF', wolf, entry('WOLF', '50', wolf)));
    await check('a made-up time', false, send('PUT', 'carnival/WOLF', wolf, entry('WOLF', 50, wolf, { timestamp: 5 })));
    await check('something extra', false, send('PUT', 'carnival/WOLF', wolf, entry('WOLF', 50, wolf, { note: 'hi' })));
    await check('changing only the score', false, send('PUT', 'carnival/GOAT/score', wolf, 999));
    await check('beating a score of the old web game', false, send('PUT', 'scores/OLDIE', goat, entry('OLDIE', 31, goat)));
    await check('adding a score to the old web game', false, send('PUT', 'scores/GOAT', goat, entry('GOAT', 31, goat)));
    await check('deleting the scores of the old web game', false, send('DELETE', 'scores', goat));
    await check('reading the scores of the old web game', true, send('GET', 'scores', null));
    await check('a name with a space', true, send('PUT', 'carnival/BIG%20WOLF', wolf, entry('BIG WOLF', 12, wolf)));
    await check('anyone reading the board', true, fetch(`${DB}/carnival.json?${NS}&orderBy="score"&limitToLast=5`).then(r => r.status));
    await check('reading anything else', false, send('GET', 'secrets', goat));
    await check('writing anything else', false, send('PUT', 'secrets', goat, 1));
    process.exit(failed ? 1 : 0);
})();
