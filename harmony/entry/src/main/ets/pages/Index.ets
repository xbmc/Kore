// SPDX-License-Identifier: Apache-2.0
import { common } from '@kit.AbilityKit';
import { preferences } from '@kit.ArkData';
import { KodiClient, Navigation, PlaybackAction, VolumeDirection, makeConnection, normalizeEndpoint } from '../kodi/KodiClient';
import { HarmonyTransport } from '../kodi/HarmonyTransport';

const INK = '#133B36';
const SUBTLE = '#41615B';
const SURFACE = '#FFFFFF';
const PAPER = '#F4F2E9';
const ACCENT = '#237265';
const KEY = '#E3EFEA';
const WARN = '#94391E';
const ENDPOINT_KEY = 'endpoint';

@Entry
@Component
struct Index {
  @State private address: string = '';
  @State private username: string = '';
  @State private password: string = '';
  @State private allowPlainHttp: boolean = false;
  @State private remember: boolean = false;
  @State private hasSaved: boolean = false;
  @State private endpoint: string = '';
  @State private busy: boolean = true;
  @State private notice: string = '';
  @State private failed: boolean = false;
  @State private player: string = 'Playback not checked';
  @State private title: string = '';
  @State private audio: string = 'Volume not checked';
  private client?: KodiClient;

  aboutToAppear(): void {
    void this.restoreEndpoint();
  }

  private async settings(): Promise<preferences.Preferences> {
    const context = this.getUIContext().getHostContext() as common.UIAbilityContext;
    return preferences.getPreferences(context, { name: 'kore_connection' });
  }

  private async restoreEndpoint(): Promise<void> {
    try {
      const store = await this.settings();
      const saved = await store.get(ENDPOINT_KEY, '');
      if (typeof saved === 'string' && saved !== '') {
        this.hasSaved = true;
        this.address = normalizeEndpoint(saved);
        this.remember = true;
      }
    } catch (_) {
      this.show('Could not read the saved address. You can still enter one manually.', true);
    } finally {
      this.busy = false;
    }
  }

  private async writeSavedEndpoint(address: string): Promise<void> {
    const store = await this.settings();
    if (address === '') {
      await store.delete(ENDPOINT_KEY);
    } else {
      await store.put(ENDPOINT_KEY, address);
    }
    await store.flush();
    this.hasSaved = address !== '';
  }

  private async forget(): Promise<void> {
    if (this.busy) {
      return;
    }
    this.busy = true;
    try {
      await this.writeSavedEndpoint('');
      this.address = '';
      this.username = '';
      this.password = '';
      this.remember = false;
      this.allowPlainHttp = false;
      this.show('Saved address removed.', false);
    } catch (_) {
      this.show('Could not remove the saved address.', true);
    } finally {
      this.busy = false;
    }
  }

  private async connect(): Promise<void> {
    if (this.busy || this.client !== undefined) {
      return;
    }
    this.busy = true;
    this.show('Testing the Kodi connection…', false);
    try {
      const connection = makeConnection(this.address, this.username, this.password, this.allowPlainHttp);
      const client = new KodiClient(new HarmonyTransport(connection));
      await client.ping();
      this.client = client;
      this.address = connection.endpoint;
      this.endpoint = connection.endpoint;
      // The transport holds session-only credentials; clear editable copies after connecting.
      this.username = '';
      this.password = '';
      this.allowPlainHttp = false;
      this.show('Connection verified.', false);
      await this.refresh(client);
      try {
        if (this.remember || this.hasSaved) {
          await this.writeSavedEndpoint(this.remember ? connection.endpoint : '');
        }
      } catch (_) {
        this.show('Connected, but the saved address could not be updated.', true);
      }
    } catch (cause) {
      this.showError(cause as Error);
    } finally {
      this.busy = false;
    }
  }

  private disconnect(): void {
    if (this.busy) {
      return;
    }
    this.client = undefined;
    this.endpoint = '';
    this.username = '';
    this.password = '';
    this.allowPlainHttp = false;
    this.player = 'Playback not checked';
    this.title = '';
    this.audio = 'Volume not checked';
    this.show('Disconnected. No further requests will be sent.', false);
  }

  private async run(task: (client: KodiClient) => Promise<void>): Promise<void> {
    const client = this.client;
    if (this.busy || client === undefined) {
      return;
    }
    this.busy = true;
    this.show('', false);
    try {
      await task(client);
    } catch (cause) {
      this.showError(cause as Error);
    } finally {
      this.busy = false;
    }
  }

  private async readPlayer(client: KodiClient): Promise<void> {
    try {
      const state = await client.playerStatus();
      if (state === undefined) {
        this.player = 'No active audio or video';
        this.title = '';
      } else {
        const type = state.type === 'video' ? 'video' : 'audio';
        this.player = state.paused ? `Paused · ${type}` : `Playing · ${type}`;
        this.title = state.title;
      }
    } catch (cause) {
      this.player = 'Playback status unavailable';
      this.title = '';
      this.showError(cause as Error);
    }
  }

  private async readAudio(client: KodiClient): Promise<void> {
    try {
      const state = await client.volumeStatus();
      this.audio = state.muted ? `${state.volume}% · Muted` : `${state.volume}% · Sound on`;
    } catch (cause) {
      this.audio = 'Volume status unavailable';
      this.showError(cause as Error);
    }
  }

  private async refresh(client: KodiClient): Promise<void> {
    await Promise.all([this.readPlayer(client), this.readAudio(client)]);
  }

  private async navigate(key: Navigation): Promise<void> {
    await this.run(async (client: KodiClient): Promise<void> => {
      await client.navigate(key);
    });
  }

  private async play(action: PlaybackAction): Promise<void> {
    await this.run(async (client: KodiClient): Promise<void> => {
      this.player = 'Playback status not checked';
      this.title = '';
      await client.playback(action);
      await this.readPlayer(client);
    });
  }

  private async volume(direction: VolumeDirection): Promise<void> {
    await this.run(async (client: KodiClient): Promise<void> => {
      this.audio = 'Volume status not checked';
      await client.changeVolume(direction);
      await this.readAudio(client);
    });
  }

  private async mute(): Promise<void> {
    await this.run(async (client: KodiClient): Promise<void> => {
      this.audio = 'Volume status not checked';
      await client.toggleMute();
      await this.readAudio(client);
    });
  }

  private show(message: string, failed: boolean): void {
    this.notice = message;
    this.failed = failed;
  }

  private showError(error: Error): void {
    this.show(error?.message || 'The request failed. Check your Kodi connection.', true);
  }

  @Builder
  heading(text: string) {
    Text(text).fontSize(22).fontWeight(FontWeight.Bold).fontColor(INK)
  }

  @Builder
  connectionPanel() {
    Column({ space: 12 }) {
      this.heading('Connect to Kodi')
      Text('Enter the address of a Kodi instance you control. Nothing connects until you request a test.')
        .fontSize(14).fontColor(SUBTLE)
      Text('Kodi HTTP(S) address').fontSize(14).fontWeight(FontWeight.Medium).fontColor(INK)
      TextInput({ text: this.address, placeholder: 'http://kodi.local:8080' })
        .accessibilityText('Kodi HTTP or HTTPS address').maxLength(512).enabled(!this.busy)
        .onChange((value: string): void => { this.address = value; this.allowPlainHttp = false; })
      Text('Basic authentication (optional)').fontSize(14).fontWeight(FontWeight.Medium).fontColor(INK)
      TextInput({ text: this.username, placeholder: 'Username' })
        .accessibilityText('Username').maxLength(256).enableAutoFill(false).enabled(!this.busy)
        .onChange((value: string): void => { this.username = value; })
      TextInput({ text: this.password, placeholder: 'Password' })
        .type(InputType.Password).showPasswordIcon(false).accessibilityText('Password').maxLength(512)
        .enableAutoFill(false).enabled(!this.busy).onChange((value: string): void => { this.password = value; })
      // Read state in each Toggle, not as a value passed to a builder, so resets and restores update the UI.
      if (this.address.trim().toLowerCase().startsWith('http://')) {
        Row({ space: 8 }) {
          Text('Allow unencrypted HTTP on a trusted local network')
            .fontSize(14).fontColor(SUBTLE).layoutWeight(1)
          Toggle({ type: ToggleType.Switch, isOn: this.allowPlainHttp })
            .selectedColor(ACCENT)
            .accessibilityText('Allow unencrypted HTTP on a trusted local network')
            .enabled(!this.busy)
            .onChange((choice: boolean): void => { this.allowPlainHttp = choice; })
        }.width('100%')
      }
      Row({ space: 8 }) {
        Text('Remember address only').fontSize(14).fontColor(SUBTLE).layoutWeight(1)
        Toggle({ type: ToggleType.Switch, isOn: this.remember })
          .selectedColor(ACCENT)
          .accessibilityText('Remember address only')
          .enabled(!this.busy)
          .onChange((choice: boolean): void => { this.remember = choice; })
      }.width('100%')
      Text('Username and password are kept only for the current session. HTTPS is safer.')
        .fontSize(13).fontColor(SUBTLE)
      Button('Test & connect').width('100%').height(50).backgroundColor(ACCENT).enabled(!this.busy)
        .onClick((): void => { void this.connect(); })
      if (this.hasSaved) {
        Button('Forget saved address').width('100%').height(44).backgroundColor(KEY).fontColor(INK)
          .enabled(!this.busy).onClick((): void => { void this.forget(); })
      }
    }.alignItems(HorizontalAlign.Start).width('100%').padding(18).backgroundColor(SURFACE).borderRadius(20)
  }

  @Builder
  remoteKey(label: string, accessibility: string, action: () => void, primary: boolean = false) {
    Button(label).layoutWeight(1).height(54).fontSize(16)
      .fontColor(primary ? Color.White : INK).backgroundColor(primary ? ACCENT : KEY)
      .accessibilityText(accessibility).enabled(!this.busy).onClick(action)
  }

  @Builder
  remotePanel() {
    Column({ space: 8 }) {
      this.heading('Navigation')
      Row({ space: 8 }) {
        Blank().layoutWeight(1)
        this.remoteKey('↑', 'Up', (): void => { void this.navigate('Up'); })
        Blank().layoutWeight(1)
      }.width('100%')
      Row({ space: 8 }) {
        this.remoteKey('←', 'Left', (): void => { void this.navigate('Left'); })
        this.remoteKey('OK', 'Select', (): void => { void this.navigate('Select'); }, true)
        this.remoteKey('→', 'Right', (): void => { void this.navigate('Right'); })
      }.width('100%')
      Row({ space: 8 }) {
        this.remoteKey('Back', 'Kodi back', (): void => { void this.navigate('Back'); })
        this.remoteKey('↓', 'Down', (): void => { void this.navigate('Down'); })
        this.remoteKey('Home', 'Kodi home', (): void => { void this.navigate('Home'); })
      }.width('100%')
    }.width('100%').alignItems(HorizontalAlign.Start).padding(18).backgroundColor(SURFACE).borderRadius(20)
  }

  @Builder
  statusPanel() {
    Column({ space: 8 }) {
      this.heading('Now on Kodi')
      Text(this.player).fontSize(16).fontWeight(FontWeight.Medium).fontColor(INK)
      if (this.title !== '') {
        Text(this.title).fontSize(14).maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis }).fontColor(SUBTLE)
      }
      Text(this.audio).fontSize(14).fontColor(SUBTLE)
      Row({ space: 8 }) {
        this.remoteKey('Refresh', 'Refresh current status', (): void => {
          void this.run((client: KodiClient): Promise<void> => this.refresh(client));
        })
        this.remoteKey('Disconnect', 'Disconnect and change connection', (): void => { this.disconnect(); })
      }.width('100%')
    }.width('100%').alignItems(HorizontalAlign.Start).padding(18).backgroundColor(SURFACE).borderRadius(20)
  }

  @Builder
  mediaPanel() {
    Column({ space: 8 }) {
      this.heading('Playback & sound')
      Text('Play resumes an active Kodi player. It never opens media.').fontSize(13).fontColor(SUBTLE)
      Row({ space: 8 }) {
        this.remoteKey('Play', 'Resume playback', (): void => { void this.play('play'); })
        this.remoteKey('Pause', 'Pause playback', (): void => { void this.play('pause'); })
        this.remoteKey('Stop', 'Stop playback', (): void => { void this.play('stop'); })
      }.width('100%')
      Row({ space: 8 }) {
        this.remoteKey('Vol −', 'Volume down', (): void => { void this.volume('decrement'); })
        this.remoteKey('Mute', 'Toggle mute', (): void => { void this.mute(); })
        this.remoteKey('Vol +', 'Volume up', (): void => { void this.volume('increment'); })
      }.width('100%')
    }.width('100%').alignItems(HorizontalAlign.Start).padding(18).backgroundColor(SURFACE).borderRadius(20)
  }

  build() {
    Scroll() {
      Column({ space: 12 }) {
        Column({ space: 4 }) {
          Text('UNOFFICIAL HARMONYOS PREVIEW').fontSize(11).fontWeight(FontWeight.Bold).fontColor('#B9E9DA')
          Text('Kore Remote').fontSize(31).fontWeight(FontWeight.Bold).fontColor(Color.White)
          Text(this.endpoint !== '' ? this.endpoint : 'A native remote for your Kodi instance')
            .fontSize(14).fontColor('#F4F2E9').maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
        }.width('100%').alignItems(HorizontalAlign.Start).padding(19).backgroundColor(INK).borderRadius(20)
        if (this.busy || this.notice !== '') {
          Row({ space: 8 }) {
            if (this.busy) {
              LoadingProgress().width(21).height(21).color(ACCENT)
            }
            Text(this.notice !== '' ? this.notice : 'Working…').fontSize(14)
              .fontColor(this.failed ? WARN : SUBTLE).layoutWeight(1)
          }.width('100%').padding({ left: 9, right: 9 })
        }
        if (this.endpoint === '') {
          this.connectionPanel()
        } else {
          this.statusPanel()
          this.remotePanel()
          this.mediaPanel()
        }
        Text('No background polling; commands already started may finish.').fontSize(12).fontColor(SUBTLE)
      }.width('100%').constraintSize({ maxWidth: 490 }).padding(14)
    }.width('100%').height('100%').align(Alignment.Top).backgroundColor(PAPER)
  }
}
