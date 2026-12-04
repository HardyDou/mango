import type { ProxyOptions } from 'vite';

export interface MangoApiProxyOptions {
  /** 目标本身就是网关时，网关按 /api 前缀路由，不能剥掉。 */
  stripApiPrefix?: boolean;
}

export function createMangoApiProxy(target: string, options: MangoApiProxyOptions = {}): ProxyOptions {
  const stripApiPrefix = options.stripApiPrefix ?? true;
  return {
    target,
    ws: true,
    changeOrigin: true,
    xfwd: true,
    rewrite: stripApiPrefix ? (path) => path.replace(/^\/api/, '') : undefined,
    configure(proxy) {
      proxy.on('proxyReq', (proxyRequest, request) => {
        if (request.headers.host) {
          proxyRequest.setHeader('X-Forwarded-Host', request.headers.host);
        }
        proxyRequest.setHeader('X-Forwarded-Prefix', '/api');
      });
    },
  };
}
