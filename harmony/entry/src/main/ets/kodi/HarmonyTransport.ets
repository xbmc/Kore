// SPDX-License-Identifier: Apache-2.0
import { http } from '@kit.NetworkKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { ConnectionConfig, RpcHttpResponse, RpcTransport } from './KodiClient';

export class HarmonyTransport implements RpcTransport {
  private connection: ConnectionConfig;

  constructor(connection: ConnectionConfig) {
    this.connection = connection;
  }

  async post(body: string): Promise<RpcHttpResponse> {
    const options: http.HttpRequestOptions = {
      method: http.RequestMethod.POST,
      header: { 'Content-Type': 'application/json' },
      extraData: body,
      expectDataType: http.HttpDataType.STRING,
      usingCache: false,
      usingProxy: false,
      connectTimeout: 3500,
      readTimeout: 4500,
      maxLimit: 256 * 1024,
      maxRedirects: 0,
      remoteValidation: 'system',
      tlsOptions: 'system'
    };
    if (this.connection.username.length > 0) {
      options.serverAuthentication = {
        credential: { username: this.connection.username, password: this.connection.password },
        authenticationType: 'basic'
      };
    }
    let request: http.HttpRequest | undefined;
    try {
      request = http.createHttp();
      const result = await request.request(this.connection.endpoint, options);
      const text = typeof result.result === 'string' ? result.result : '';
      return { status: result.responseCode, body: text };
    } catch (cause) {
      const error = cause as BusinessError;
      if (error?.code === 2300028) {
        throw new Error('Kodi did not respond in time. Check its address and your network.');
      }
      if (error?.code === 2300047) {
        throw new Error('Redirect refused. Enter the final Kodi JSON-RPC address.');
      }
      if (error?.code === 2300035 || error?.code === 2300051 || error?.code === 2300060) {
        throw new Error('TLS validation failed. Use an HTTPS address with a certificate trusted by HarmonyOS.');
      }
      throw new Error('Could not reach Kodi. Check the address, network and Kodi web server.');
    } finally {
      if (request !== undefined) {
        request.destroy();
      }
    }
  }
}
