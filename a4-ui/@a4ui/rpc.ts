/* ========================================================= */
/* ======== Generated file - do not modify directly ======== */
/* ========================================================= */

const doJsonIo = <I, O>(url: string, method: string, body: I,
                        headers: Map<string, string>, mediaType?: string): Promise<O> => {
  const options: any = {method, headers: {}}
  if (mediaType) {
    options.headers["Content-Type"] = mediaType
  }
  if (body) {
    options.body = body
  }
  headers.forEach((v, k) => options.headers[k] = v)
  return fetch(url, options)
    .then(response => Promise
      .resolve(response.json() as O)
      .catch(cause => Promise.reject({ response, cause }))
    )
}

/* ====================================== */
/* ============= RPC types ============== */
/* ====================================== */

export interface A4Backend {
  addr?: A4Sock;
  weight?: number;
  priority?: number;
  state?: A4BackendState;
}

export const enum A4BackendState {
  Up = "Up",
  Down = "Down",
  Unknown = "Unknown",
}

export interface A4Config {
  Seed?: number;
  id?: string;
  description?: string;
  servers?: A4Server[];
}

export interface A4ConfigState {
  active?: A4Config;
  inactive?: A4Config;
}

export interface A4Disc {
  DefaultIntervalMs?: number;
  DefaultTimeoutMs?: number;
  http?: A4DiscHttp;
  exec?: A4DiscExec;
  k8s?: A4DiscK8s;
  intervalMs?: number;
  timeoutMs?: number;
}

export interface A4DiscExec {
  command?: string;
  args?: string[];
  format?: A4Format;
}

export interface A4DiscHttp {
  endpoint?: string;
  format?: A4Format;
}

export interface A4DiscK8s {
  apiUri?: string;
  tokenPath?: string;
  namespace?: string;
  service?: string;
  port?: number;
}

export const enum A4Format {
  text = "text",
  json = "json",
}

export interface A4HealthCheck {
  DefaultIntervalMs?: number;
  DefaultTimeoutMs?: number;
  intervalMs?: number;
  timeoutMs?: number;
  exec?: A4HealthExec;
}

export interface A4HealthExec {
  command?: string;
  args?: string[];
}

export interface A4Match {
  op?: A4MatchOp;
  pool?: A4Pool;
  discover?: A4Disc;
  healthCheck?: A4HealthCheck;
  tls?: A4Tls;
}

export interface A4MatchOp {
  sni?: A4StringOp;
  host?: A4StringOp;
}

export interface A4Pool {
  type?: A4PoolType;
  hosts?: A4Backend[];
}

export const enum A4PoolType {
  roundRobin = "roundRobin",
  leastConn = "leastConn",
  ipHash = "ipHash",
  weight = "weight",
}

export interface A4Server {
  id?: string;
  addr?: A4Sock;
  match?: A4Match[];
  tls?: A4ServerTls;
  tcp?: A4Tcp;
  udp?: A4Udp;
}

export interface A4ServerTls {
  protocols?: string[];
  ciphers?: string[];
  base?: A4Tls;
}

export interface A4Sock {
  host?: string;
  port?: number;
}

export interface A4Stats {
  timestampMs?: number;
  configId?: string;
  servers?: A4StatsServer[];
  backends?: A4StatsBackend[];
  history?: A4StatsHistory;
}

export interface A4StatsBackend {
  id?: string;
  serverId?: string;
  serverType?: string;
  matchLabel?: string;
  poolType?: string;
  host?: string;
  port?: number;
  state?: string;
  activeConnections?: number;
  totalConnections?: number;
  rxBytes?: number;
  txBytes?: number;
  rxBps?: number;
  txBps?: number;
}

export interface A4StatsHistory {
  timestamps?: number[];
  series?: A4StatsSeries[];
}

export interface A4StatsSeries {
  id?: string;
  rxBps?: number[];
  txBps?: number[];
}

export interface A4StatsServer {
  id?: string;
  serverType?: string;
  activeConnections?: number;
  activeTlsHandshakes?: number;
  rejectedConnections?: number;
  rejectedTlsHandshakes?: number;
  tlsHandshakeTimeouts?: number;
}

export interface A4StringOp {
  equals?: string;
  endsWith?: string;
  startsWith?: string;
}

export interface A4Tcp {
  DefaultMaxConnectionsPerIp?: number;
  DefaultTlsHandshakeTimeoutMs?: number;
  DefaultMaxTlsHandshakes?: number;
  DefaultTlsReloadIntervalMs?: number;
  maxConnectionsPerIp?: number;
  tlsHandshakeTimeoutMs?: number;
  maxTlsHandshakes?: number;
  tlsReloadIntervalMs?: number;
}

export interface A4Tls {
  certPath?: string;
  keyPath?: string;
  open?: boolean;
}

export interface A4Udp {
  bufferSize?: number;
  idleTimeoutMs?: number;
  maxSessions?: number;
}

export interface A4Validation {
  args?: string[];
  format?: string;
  key?: string;
  name?: string;
  message?: string;
}


/* ====================================== */
/* ============ RPC methods ============= */
/* ====================================== */

/*
Source controllers:

- io.vacco.a4lb.web.A4ApiHdl

 */

export const apiV1ConfigDelete = (configId: string): Promise<boolean> => {
  let path = "/api/v1/config"
  const qParams = new URLSearchParams()
  if (configId) {
    qParams.append("configId", configId.toString())
  }
  path = `${path}?${qParams.toString()}`
  return doJsonIo(path, "DELETE",
      undefined
    ,
    new Map(),
    undefined
  )
}

export const apiV1ConfigGet = (configId: string): Promise<A4Config> => {
  let path = "/api/v1/config"
  const qParams = new URLSearchParams()
  if (configId) {
    qParams.append("configId", configId.toString())
  }
  path = `${path}?${qParams.toString()}`
  return doJsonIo(path, "GET",
      undefined
    ,
    new Map(),
    undefined
  )
}

export const apiV1ConfigListGet = (): Promise<A4Config[]> => {
  let path = "/api/v1/config/list"
  return doJsonIo(path, "GET",
      undefined
    ,
    new Map(),
    undefined
  )
}

export const apiV1ConfigSelectGet = (configId: string): Promise<A4ConfigState> => {
  let path = "/api/v1/config/select"
  const qParams = new URLSearchParams()
  if (configId) {
    qParams.append("configId", configId.toString())
  }
  path = `${path}?${qParams.toString()}`
  return doJsonIo(path, "GET",
      undefined
    ,
    new Map(),
    undefined
  )
}

export const apiV1StatsGet = (): Promise<A4Stats> => {
  let path = "/api/v1/stats"
  return doJsonIo(path, "GET",
      undefined
    ,
    new Map(),
    undefined
  )
}

export const apiV1ConfigPost = (configId: string, arg1: A4Config): Promise<A4Validation[]> => {
  let path = "/api/v1/config"
  const qParams = new URLSearchParams()
  if (configId) {
    qParams.append("configId", configId.toString())
  }
  path = `${path}?${qParams.toString()}`
  return doJsonIo(path, "POST",
      JSON.stringify(arg1)
    ,
    new Map(),
    "application/json"
  )
}