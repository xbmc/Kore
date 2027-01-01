// SPDX-License-Identifier: Apache-2.0

export interface ConnectionConfig {
  endpoint: string;
  username: string;
  password: string;
}

function validIpv4(host: string): boolean {
  const parts = host.split('.');
  return parts.length === 4 && parts.every((part: string): boolean =>
    /^(0|[1-9][0-9]{0,2})$/.test(part) && Number(part) <= 255);
}

function validIpv6(host: string): boolean {
  const halves = host.split('::');
  if (halves.length > 2 || (halves.length === 1 && !host.includes(':'))) {
    return false;
  }
  let blocks = 0;
  for (let halfIndex = 0; halfIndex < halves.length; halfIndex += 1) {
    if (halves[halfIndex] === '') {
      continue;
    }
    const parts = halves[halfIndex].split(':');
    for (let i = 0; i < parts.length; i += 1) {
      const part = parts[i];
      if (/^[a-f0-9]{1,4}$/i.test(part)) {
        blocks += 1;
      } else if (i === parts.length - 1 && halfIndex === halves.length - 1 && validIpv4(part)) {
        blocks += 2;
      } else {
        return false;
      }
    }
  }
  return halves.length === 1 ? blocks === 8 : blocks < 8;
}

function validHost(host: string): boolean {
  if (host.startsWith('[')) {
    return validIpv6(host.slice(1, -1));
  }
  if (host.length > 253) {
    return false;
  }
  if (/^[\d.]+$/.test(host)) {
    return validIpv4(host);
  }
  const labels = host.split('.');
  // Reject curl's legacy numeric host spellings, not just malformed dotted IPv4.
  if (/^(\d+|0x[0-9a-f]+)$/i.test(labels[labels.length - 1])) {
    return false;
  }
  return labels.every((label: string): boolean =>
    /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/i.test(label));
}

export function normalizeEndpoint(input: string): string {
  const address = input.trim();
  const match = /^(https?):\/\/(\[[0-9a-f:.]+\]|[a-z0-9.-]+)(?::([0-9]{1,5}))?(\/[-a-z0-9_.~/]*)?$/i.exec(address);
  if (address.length > 512 || !match || !validHost(match[2])) {
    throw new Error('Enter a valid HTTP(S) Kodi address without embedded credentials, queries or fragments.');
  }
  const port = match[3] === undefined ? 0 : Number(match[3]);
  if (match[3] !== undefined && (port < 1 || port > 65535)) {
    throw new Error('Port must be between 1 and 65535.');
  }
  let path = match[4];
  if (path === undefined || path === '/') {
    path = '/jsonrpc';
  } else if (!path.endsWith('/jsonrpc') ||
    path.slice(1).split('/').some((part: string): boolean => part === '' || part === '.' || part === '..')) {
    throw new Error('Use the server origin or a path ending in /jsonrpc.');
  }
  const portPart = port === 0 ? '' : `:${port}`;
  return `${match[1].toLowerCase()}://${match[2].toLowerCase()}${portPart}${path}`;
}

export function makeConnection(input: string, username: string, password: string,
  allowPlainHttp: boolean): ConnectionConfig {
  const endpoint = normalizeEndpoint(input);
  const hasAuth = username.length > 0 || password.length > 0;
  if (hasAuth && (username.length === 0 || password.length === 0)) {
    throw new Error('Enter both username and password, or leave both empty.');
  }
  if (username.length > 256 || password.length > 512 || /[\x00-\x1f\x7f:]/.test(username) ||
    /[\x00-\x1f\x7f]/.test(password)) {
    throw new Error('Basic authentication does not allow control characters or a colon in the username.');
  }
  if (endpoint.startsWith('http:') && !allowPlainHttp) {
    throw new Error('HTTP is unencrypted. Use HTTPS or confirm that this is a trusted local network.');
  }
  return { endpoint: endpoint, username: username, password: password };
}

export type Navigation = 'Up' | 'Down' | 'Left' | 'Right' | 'Select' | 'Back' | 'Home';
export type PlaybackAction = 'play' | 'pause' | 'stop';
export type VolumeDirection = 'increment' | 'decrement';

export interface RpcHttpResponse {
  status: number;
  body: string;
}

export interface RpcTransport {
  post(body: string): Promise<RpcHttpResponse>;
}

interface RpcRequest {
  jsonrpc: string;
  id: number;
  method: string;
  params?: Object;
}

interface RpcErrorData {
  code: number;
}

interface RpcReply<T> {
  jsonrpc: string;
  id: number;
  error?: RpcErrorData;
  result?: T;
}

interface PlayerRequest {
  playerid: number;
}

interface PlayPauseRequest {
  playerid: number;
  play: boolean;
}

interface SetVolumeRequest {
  volume: VolumeDirection;
}

interface SetMuteRequest {
  mute: string;
}

interface PropertiesRequest {
  properties: string[];
}

interface PlayerPropertiesRequest {
  playerid: number;
  properties: string[];
}

interface PlayingItem {
  title?: string;
  label?: string;
}

interface ItemResult {
  item: PlayingItem;
}

interface PlayerSpeed {
  speed: number;
}

interface PlayerInfo {
  playerid: number;
  type: string;
}

export interface VolumeStatus {
  volume: number;
  muted: boolean;
}

export interface PlayerStatus {
  type: string;
  title: string;
  paused: boolean;
}

export class KodiClient {
  private nextId: number = 1;
  private transport: RpcTransport;

  constructor(transport: RpcTransport) {
    this.transport = transport;
  }

  private async invoke<T>(method: string, params?: Object): Promise<T> {
    const id = this.nextId++;
    const request: RpcRequest = { jsonrpc: '2.0', id: id, method: method, params: params };
    const response = await this.transport.post(JSON.stringify(request));
    if (response.status === 401 || response.status === 403) {
      throw new Error('Kodi denied access. Check credentials and web server permissions.');
    }
    if (response.status >= 300 && response.status < 400) {
      throw new Error('Redirect refused. Enter the final Kodi JSON-RPC address.');
    }
    if (response.status !== 200) {
      throw new Error(`Kodi returned HTTP ${response.status}. Check the address and port.`);
    }
    let reply: RpcReply<T>;
    try {
      reply = JSON.parse(response.body) as RpcReply<T>;
    } catch (_) {
      throw new Error('The server did not return valid JSON. Check the /jsonrpc address.');
    }
    if (!reply || typeof reply !== 'object' || reply.jsonrpc !== '2.0' || reply.id !== id) {
      throw new Error('Unexpected JSON-RPC response or request ID.');
    }
    if (reply.error !== undefined) {
      const code = reply.error && reply.error.code;
      const suffix = Number.isSafeInteger(code) ? ` (code ${code})` : '';
      // Never show the remote error text, which can contain URLs, media paths or secrets.
      throw new Error(`Kodi rejected the command${suffix}.`);
    }
    if (reply.result === undefined || reply.result === null) {
      throw new Error('Kodi returned no JSON-RPC result.');
    }
    return reply.result;
  }

  async ping(): Promise<void> {
    if (await this.invoke<string>('JSONRPC.Ping') !== 'pong') {
      throw new Error('The server did not return Kodi’s expected ping response.');
    }
  }

  async navigate(key: Navigation): Promise<void> {
    if (key !== 'Up' && key !== 'Down' && key !== 'Left' && key !== 'Right' &&
      key !== 'Select' && key !== 'Back' && key !== 'Home') {
      throw new Error('Unsupported navigation key.');
    }
    await this.expectOk(`Input.${key}`);
  }

  async playback(action: PlaybackAction): Promise<void> {
    if (action !== 'play' && action !== 'pause' && action !== 'stop') {
      throw new Error('Unsupported playback action.');
    }
    const player = await this.activePlayer();
    if (player === undefined) {
      throw new Error('No active Kodi audio or video player. Start an item on Kodi first.');
    }
    if (action === 'stop') {
      const params: PlayerRequest = { playerid: player.playerid };
      await this.expectOk('Player.Stop', params);
      return;
    }
    const params: PlayPauseRequest = { playerid: player.playerid, play: action === 'play' };
    const state = await this.invoke<PlayerSpeed>('Player.PlayPause', params);
    this.checkSpeed(state);
  }

  async volumeStatus(): Promise<VolumeStatus> {
    const params: PropertiesRequest = { properties: ['volume', 'muted'] };
    const result = await this.invoke<VolumeStatus>('Application.GetProperties', params);
    if (!this.validVolume(result.volume) || typeof result.muted !== 'boolean') {
      throw new Error('Kodi returned an invalid volume or mute state.');
    }
    return result;
  }

  async changeVolume(direction: VolumeDirection): Promise<number> {
    if (direction !== 'increment' && direction !== 'decrement') {
      throw new Error('Unsupported volume action.');
    }
    const params: SetVolumeRequest = { volume: direction };
    const result = await this.invoke<number>('Application.SetVolume', params);
    if (!this.validVolume(result)) {
      throw new Error('Kodi returned an invalid volume.');
    }
    return result;
  }

  async toggleMute(): Promise<boolean> {
    const params: SetMuteRequest = { mute: 'toggle' };
    const result = await this.invoke<boolean>('Application.SetMute', params);
    if (typeof result !== 'boolean') {
      throw new Error('Kodi returned an invalid mute state.');
    }
    return result;
  }

  async playerStatus(): Promise<PlayerStatus | undefined> {
    const player = await this.activePlayer();
    if (player === undefined) {
      return undefined;
    }
    const propsParams: PlayerPropertiesRequest = { playerid: player.playerid, properties: ['speed'] };
    const itemParams: PlayerPropertiesRequest = { playerid: player.playerid, properties: ['title'] };
    const results = await Promise.all([
      this.invoke<PlayerSpeed>('Player.GetProperties', propsParams),
      this.invoke<ItemResult>('Player.GetItem', itemParams)
    ]);
    const state = results[0] as PlayerSpeed;
    const itemResult = results[1] as ItemResult;
    this.checkSpeed(state);
    const item = itemResult.item;
    if (!item || typeof item !== 'object' || Array.isArray(item)) {
      throw new Error('Kodi returned invalid current item details.');
    }
    const title = typeof item.title === 'string' && item.title.trim().length > 0 ? item.title : item.label;
    const label = typeof title === 'string' ? title.replace(/[\x00-\x1f\x7f]/g, ' ').trim().slice(0, 160) : '';
    return { type: player.type, title: label, paused: state.speed === 0 };
  }

  private async activePlayer(): Promise<PlayerInfo | undefined> {
    const players = await this.invoke<PlayerInfo[]>('Player.GetActivePlayers');
    if (!Array.isArray(players)) {
      throw new Error('Kodi returned an invalid active-player list.');
    }
    let video: PlayerInfo | undefined = undefined;
    let audio: PlayerInfo | undefined = undefined;
    for (const player of players) {
      if (!player || !Number.isSafeInteger(player.playerid) || player.playerid < 0 ||
        typeof player.type !== 'string') {
        throw new Error('Kodi returned an invalid player ID or type.');
      }
      if (player.type === 'video' && video === undefined) {
        video = player;
      } else if (player.type === 'audio' && audio === undefined) {
        audio = player;
      }
    }
    return video ?? audio;
  }

  private async expectOk(method: string, params?: Object): Promise<void> {
    if (await this.invoke<string>(method, params) !== 'OK') {
      throw new Error('Kodi did not acknowledge the command.');
    }
  }

  private validVolume(volume: number): boolean {
    return Number.isSafeInteger(volume) && volume >= 0 && volume <= 100;
  }

  private checkSpeed(state: PlayerSpeed): void {
    if (!Number.isSafeInteger(state.speed)) {
      throw new Error('Kodi returned an invalid playback state.');
    }
  }
}
