// SPDX-License-Identifier: Apache-2.0
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createServer, request } from 'node:http';
import { test } from 'node:test';
import { KodiClient, makeConnection, normalizeEndpoint } from '../entry/src/main/ets/kodi/KodiClient.ts';

const SECRET = 'fake:password-测试';
const USERNAME = 'mock-user';
const AUTH = `Basic ${Buffer.from(`${USERNAME}:${SECRET}`).toString('base64')}`;

async function withMock(handler, exercise, { credentials = false, timeout } = {}) {
  const seen = [];
  const serverErrors = [];
  const server = createServer(async (incoming, outgoing) => {
    try {
      assert.equal(incoming.method, 'POST');
      assert.equal(incoming.url, '/jsonrpc');
      assert.equal(incoming.headers['content-type'], 'application/json');
      assert.equal(incoming.headers.authorization, credentials ? AUTH : undefined);
      let body = '';
      for await (const chunk of incoming) {
        body += chunk;
      }
      const call = JSON.parse(body);
      assert.equal(call.jsonrpc, '2.0');
      assert.ok(Number.isSafeInteger(call.id));
      assert.ok(!seen.some(previous => previous.id === call.id), 'request IDs must be unique');
      seen.push(call);
      handler(call, outgoing);
    } catch (error) {
      serverErrors.push(error);
      outgoing.writeHead(500).end();
    }
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const { port } = server.address();
  const config = makeConnection(`http://127.0.0.1:${port}`, credentials ? USERNAME : '',
    credentials ? SECRET : '', true);
  // This Node-only adapter keeps the test on loopback. The app uses HarmonyTransport.
  const client = new KodiClient({
    post: body => new Promise((resolve, reject) => {
      const headers = { 'Content-Type': 'application/json' };
      if (config.username !== '') {
        headers.Authorization = `Basic ${Buffer.from(`${config.username}:${config.password}`).toString('base64')}`;
      }
      const post = request(config.endpoint, {
        method: 'POST', headers, signal: AbortSignal.timeout(timeout ?? 3000)
      }, response => {
        let result = '';
        response.setEncoding('utf8');
        response.on('data', text => { result += text; });
        response.on('error', reject);
        response.on('end', () => resolve({ status: response.statusCode, body: result }));
      });
      post.on('error', reject);
      post.end(body);
    })
  });
  try {
    assert.equal(seen.length, 0, 'client creation must not contact Kodi');
    await exercise(client, seen);
    assert.deepEqual(serverErrors, []);
  } finally {
    server.closeAllConnections();
    await new Promise(resolve => server.close(resolve));
  }
}

function reply(outgoing, call, result) {
  outgoing.writeHead(200, { 'Content-Type': 'application/json' });
  outgoing.end(JSON.stringify({ jsonrpc: '2.0', id: call.id, result }));
}

test('validates Kodi HTTP(S) origins, IPs, bounds, and direct proxy paths', () => {
  assert.equal(normalizeEndpoint(' HTTP://Kodi.Local:8080/ '), 'http://kodi.local:8080/jsonrpc');
  assert.equal(normalizeEndpoint('https://kodi.example/Room/v1/jsonrpc'), 'https://kodi.example/Room/v1/jsonrpc');
  assert.equal(normalizeEndpoint('https://[2001:DB8::1]:65535/jsonrpc'), 'https://[2001:db8::1]:65535/jsonrpc');
  assert.equal(normalizeEndpoint('http://[::ffff:192.0.2.1]'), 'http://[::ffff:192.0.2.1]/jsonrpc');
  assert.equal(normalizeEndpoint('http://[2001:db8:0:0:0:0:0:1]'), 'http://[2001:db8:0:0:0:0:0:1]/jsonrpc');
  for (const address of [
    '', 'kodi.local', 'file:///jsonrpc', 'ftp://kodi', 'http://user:secret@kodi/jsonrpc',
    'http://user%40kodi/jsonrpc', 'http://kodi/jsonrpc?x=1', 'http://kodi/jsonrpc#hello',
    'http://kodi\\evil/jsonrpc', 'http://kodi/:secret/jsonrpc', 'http://kodi:0', 'http://kodi:65536',
    'http://kodi:8080garbage', 'http://kodi/not-kodi', 'http://kodi/prefix/../jsonrpc',
    'http://kodi/%2e%2e/jsonrpc', 'http://kodi/prefix//jsonrpc', 'http://kodi//jsonrpc',
    'http://127.01.0.1', 'http://256.1.1.1', 'http://0x7f000001', 'http://127.1', 'http://12345',
    'http://-kodi', 'http://kodi-.lan', 'http://kodi..lan', 'http://192.168.0.255.', 'http://bad name.lan',
    'http://[::g]', 'http://[abc]', 'http://[1:2:3:4:5:6:7]', 'http://[1:2:3:4:5:6:7:8:9]',
    'http://[1::2::3]', 'http://[192.0.2.1::]', 'http://[::192.0.2.256]', 'http://[fe80::1%25eth0]'
  ]) {
    assert.throws(() => normalizeEndpoint(address), Error, address);
  }
});

test('requires HTTP consent and bounds optional session-only Basic credentials', () => {
  assert.throws(() => makeConnection('http://kodi', '', '', false), /HTTP is unencrypted/);
  assert.throws(() => makeConnection('http://kodi', USERNAME, SECRET, false), /HTTP is unencrypted/);
  assert.throws(() => makeConnection('https://kodi', '', SECRET, false), /both username and password/);
  assert.throws(() => makeConnection('https://kodi', USERNAME, '', false), /both username and password/);
  assert.throws(() => makeConnection('https://kodi', 'bad:username', SECRET, false), /colon in the username/);
  assert.throws(() => makeConnection('https://kodi', USERNAME, 'x\nAuthorization:x', false), /control characters/);
  assert.throws(() => makeConnection('https://kodi', USERNAME, 'x'.repeat(513), false), Error);
  assert.deepEqual(makeConnection('https://kodi', USERNAME, SECRET, false), {
    endpoint: 'https://kodi/jsonrpc', username: USERNAME, password: SECRET
  });
});

test('pings, then sends only the explicit navigation actions', async () => {
  await withMock((call, out) => reply(out, call, call.method === 'JSONRPC.Ping' ? 'pong' : 'OK'), async (client, seen) => {
    await client.ping();
    assert.deepEqual(seen.map(call => call.method), ['JSONRPC.Ping']);
    const directions = ['Up', 'Left', 'Right', 'Down', 'Select', 'Back', 'Home'];
    for (const direction of directions) {
      await client.navigate(direction);
    }
    await assert.rejects(client.navigate('ExecuteAction'), /Unsupported navigation key/);
    assert.deepEqual(seen.map(call => call.method), ['JSONRPC.Ping', ...directions.map(key => `Input.${key}`)]);
    for (const call of seen) {
      assert.equal(call.params, undefined);
      assert.ok(!JSON.stringify(call).includes(SECRET));
    }
  }, { credentials: true });
});

test('uses the current player ID and explicit play, pause and stop (never Player.Open)', async () => {
  let id = 7;
  await withMock((call, out) => {
    if (call.method === 'Player.GetActivePlayers') {
      reply(out, call, [{ playerid: 0, type: 'audio' }, { playerid: id++, type: 'video' }]);
    } else {
      reply(out, call, call.method === 'Player.Stop' ? 'OK' : { speed: call.params.play ? 1 : 0 });
    }
  }, async (client, seen) => {
    await client.playback('pause');
    await client.playback('play');
    await client.playback('stop');
    await assert.rejects(client.playback('open'), /Unsupported playback action/);
    assert.deepEqual(seen.map(({ method, params }) => [method, params]), [
      ['Player.GetActivePlayers', undefined], ['Player.PlayPause', { playerid: 7, play: false }],
      ['Player.GetActivePlayers', undefined], ['Player.PlayPause', { playerid: 8, play: true }],
      ['Player.GetActivePlayers', undefined], ['Player.Stop', { playerid: 9 }]
    ]);
  });
});

test('returns idle for empty/photo-only players without a playback command', async () => {
  let empty = true;
  await withMock((call, out) => reply(out, call, empty ? [] : [{ playerid: 2, type: 'picture' }]),
    async (client, seen) => {
      assert.equal(await client.playerStatus(), undefined);
      empty = false;
      assert.equal(await client.playerStatus(), undefined);
      await assert.rejects(client.playback('play'), /No active Kodi audio or video player/);
      assert.deepEqual(seen.map(call => call.method), Array(3).fill('Player.GetActivePlayers'));
    });
});

test('reads paused status and label without requesting files or artwork', async () => {
  await withMock((call, out) => {
    switch (call.method) {
      case 'Player.GetActivePlayers': return reply(out, call, [{ playerid: 0, type: 'audio' }]);
      case 'Player.GetProperties': return reply(out, call, { speed: 0 });
      case 'Player.GetItem': return reply(out, call, { item: { title: ' ', label: 'Mock\nItem' } });
      default: assert.fail(`Unexpected method: ${call.method}`);
    }
  }, async (client, seen) => {
    assert.deepEqual(await client.playerStatus(), { type: 'audio', title: 'Mock Item', paused: true });
    assert.deepEqual(seen.slice(1).map(({ method, params }) => [method, params]).sort(), [
      ['Player.GetItem', { playerid: 0, properties: ['title'] }],
      ['Player.GetProperties', { playerid: 0, properties: ['speed'] }]
    ]);
  });
});

test('reads and adjusts volume and mute with Kodi arguments', async () => {
  await withMock((call, out) => {
    if (call.method === 'Application.GetProperties') {
      return reply(out, call, { volume: 42, muted: false });
    }
    return reply(out, call, call.method === 'Application.SetMute' ? true : 43);
  }, async (client, seen) => {
    assert.deepEqual(await client.volumeStatus(), { volume: 42, muted: false });
    assert.equal(await client.changeVolume('increment'), 43);
    assert.equal(await client.changeVolume('decrement'), 43);
    assert.equal(await client.toggleMute(), true);
    await assert.rejects(client.changeVolume('unknown'), /Unsupported volume action/);
    assert.deepEqual(seen.map(({ method, params }) => [method, params]), [
      ['Application.GetProperties', { properties: ['volume', 'muted'] }],
      ['Application.SetVolume', { volume: 'increment' }],
      ['Application.SetVolume', { volume: 'decrement' }],
      ['Application.SetMute', { mute: 'toggle' }]
    ]);
  });
});

test('handles authorization, redirects, non-JSON, mismatched IDs and sanitized RPC failures', async () => {
  const cases = [
    [(call, out) => out.writeHead(401).end(SECRET), /denied access/],
    [(call, out) => out.writeHead(403).end(SECRET), /denied access/],
    [(call, out) => out.writeHead(307, { Location: '/other-origin' }).end(), /Redirect refused/],
    [(call, out) => out.writeHead(404).end(), /HTTP 404/],
    [(call, out) => out.writeHead(200).end('<html>'), /valid JSON/],
    [(call, out) => out.writeHead(200).end('null'), /Unexpected JSON-RPC/],
    [(call, out) => reply(out, { id: '1' }, 'pong'), /Unexpected JSON-RPC/],
    [(call, out) => reply(out, call, null), /no JSON-RPC result/],
    [(call, out) => reply(out, call, 'not pong'), /expected ping response/],
    [(call, out) => out.writeHead(200).end(JSON.stringify({ jsonrpc: '2.0', id: call.id,
      error: { code: -32601, message: SECRET }
    })), /Kodi rejected the command \(code -32601\)/]
  ];
  for (const [handler, pattern] of cases) {
    await withMock(handler, async (client, seen) => {
      await assert.rejects(client.ping(), error => pattern.test(error.message) && !error.message.includes(SECRET));
      assert.equal(seen.length, 1);
    });
  }
});

test('rejects corrupt action and status payloads', async () => {
  await withMock((call, out) => reply(out, call, {
    'Input.Home': 'invalid',
    'Application.GetProperties': { volume: 101, muted: true },
    'Application.SetMute': 'false',
    'Application.SetVolume': 50.5,
    'Player.GetActivePlayers': [{ playerid: -1, type: 'video' }]
  }[call.method]), async client => {
    await assert.rejects(client.navigate('Home'), /did not acknowledge/);
    await assert.rejects(client.volumeStatus(), /invalid volume or mute/);
    await assert.rejects(client.toggleMute(), /invalid mute state/);
    await assert.rejects(client.changeVolume('increment'), /invalid volume/);
    await assert.rejects(client.playerStatus(), /invalid player ID/);
  });
});

test('does not retry a timed-out control command', async () => {
  await withMock(() => undefined, async (client, seen) => {
    await assert.rejects(client.navigate('Back'), { name: 'AbortError' });
    assert.deepEqual(seen.map(call => call.method), ['Input.Back']);
  }, { timeout: 180 });
});
