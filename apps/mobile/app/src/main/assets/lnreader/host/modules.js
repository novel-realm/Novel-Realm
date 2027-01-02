// The modules a program can ask for: the names and the behaviour of LNReader 2.1.5, src/plugins/pluginManager.ts and
// src/plugins/helpers. The libraries load only for a program that names them.
var __novelStatus = {
    Unknown: 'Unknown', Ongoing: 'Ongoing', Completed: 'Completed', Licensed: 'Licensed',
    PublishingFinished: 'Publishing Finished', Cancelled: 'Cancelled', OnHiatus: 'On Hiatus',
    STUB: 'STUB', Inactive: 'Inactive'
};

var __pluginErrorModule = (function () {
    var PluginError = {
        Captcha: 'Captcha error, please open in webview',
        Cloudflare: 'Cloudflare is blocking requests. Try again later.',
        RateLimited: 'Too many requests (429). Please try again later.',
        NotFound: 'Content not found (404), it may have been removed from this source.',
        NovelNotFound: 'Novel not found (404), it may have been removed from this source.',
        ChapterNotFound: 'Chapter not found (404), it may have been removed from this source.',
        AuthRequired: 'Authentication required. Please log in via WebView.',
        EmptyContent: 'No readable content was found.',
        InvalidResponse: 'Invalid response from source.',
        NetworkError: 'Could not reach site, please try to open in webview.'
    };
    var codes = Object.values(PluginError);
    var byStatus = {
        401: PluginError.AuthRequired, 403: PluginError.Cloudflare, 404: PluginError.NotFound,
        429: PluginError.RateLimited, 503: PluginError.Cloudflare
    };
    var titles = [
        'bot verification', 'you are being redirected...', 'un instant...', 'one moment...',
        'just a moment...', 'redirecting...', 'attention required! | cloudflare'
    ];
    function site(address) {
        var host = (String(address).match(/^https?:\/\/([^/?#]+)/i)?.[1] || '').toLowerCase().replace(/^www\./, '');
        return host.includes('.') ? host.slice(0, host.lastIndexOf('.')) : host;
    }
    function createPluginError(code, options) {
        var error = new Error(options?.message || code);
        error.name = 'PluginError';
        error.code = code;
        if (options?.status !== undefined) error.status = options.status;
        if (options?.url) error.url = options.url;
        return error;
    }
    function httpError(status, message, url) {
        var code = byStatus[status] || PluginError.NetworkError;
        var plain = code === PluginError.NetworkError && status
            ? 'Could not reach site (' + status + '), please try to open in webview.' : code;
        return createPluginError(code, { status, message: message || plain, url });
    }
    function checkResponse(response, options) {
        if (response.ok || (options?.search && response.status === 404)) return response;
        var known = { status: response.status, message: options?.message, url: response.url || undefined };
        if (response.status === 404 && options?.notFoundCode) throw createPluginError(options.notFoundCode, known);
        throw httpError(response.status, options?.message, known.url);
    }
    function isChallengeHtml(html, asked, answered) {
        var from = asked && site(asked), to = answered && site(answered);
        if (from && to && from !== to) return true;
        var title = (String(html).match(/<title[^>]*>([^<]*)<\/title>/i)?.[1] || '').trim().toLowerCase();
        return !!title && (titles.includes(title) || /\bcloudflare\b/i.test(title));
    }
    function assertNoChallenge(html, asked, answered, message) {
        if (isChallengeHtml(html, asked, answered)) {
            throw createPluginError(PluginError.Captcha, { status: 403, message, url: answered || asked });
        }
    }
    function isPluginError(error) { return error instanceof Error && codes.includes(error.code); }
    return {
        PluginError, NovelStatus: __novelStatus, createPluginError, httpError, checkResponse, isChallengeHtml,
        assertNoChallenge, isPluginError
    };
})();

// What LNReader adds to the requests of its own functions, and the app the user agent. A header of the program replaces
// the one here, and Headers made by the program leave as they are.
var __added = { 'Accept': '*/*', 'Accept-Language': '*', 'Sec-Fetch-Mode': 'cors', 'Cache-Control': 'max-age=0' };

function __init(init) {
    if (init?.headers instanceof Headers) return init;
    const headers = new Headers(__added);
    for (const [name, value] of new Headers(init?.headers)) headers.set(name, value);
    return { ...init, headers };
}

function __fetchApi(address, init) { return fetch(address, __init(init)); }

async function __fetchText(address, init, encoding) {
    try {
        const response = await __fetchApi(address, init);
        return response.ok ? __decode(__octets(await response.arrayBuffer()), encoding || 'utf-8') : '';
    } catch {
        return '';
    }
}

// A frame of gRPC-web: one octet for the compression, four for the length, then the message.
async function __fetchProto(ask, address, init) {
    const root = protobuf.parse(ask.proto).root, Asked = root.lookupType(ask.requestType);
    if (Asked.verify(ask.requestData)) throw new Error('Invalid Proto');
    const message = Asked.encode(ask.requestData).finish(), frame = new Uint8Array(5 + message.length);
    new DataView(frame.buffer).setUint32(1, message.length);
    frame.set(message, 5);
    const response = await fetch(address, { method: 'POST', ...__init(init), body: frame });
    const reply = new Uint8Array(await response.arrayBuffer());
    const length = new DataView(reply.buffer).getUint32(1);
    return root.lookupType(ask.responseType).decode(reply.slice(5, 5 + length));
}

// A page of the site itself, built by a browser out of sight.
async function __fetchViaWebview(address, options) {
    const site = globalThis.sourcePlugin?.site;
    if (!site) throw new Error('fetchViaWebview: plugin site is not configured');
    const asked = new URL(address), own = new URL(site);
    if (asked.origin !== own.origin) {
        throw new Error('fetchViaWebview: cross-origin URL (' + asked.origin + ') is not allowed for ' + own.origin);
    }
    return JSON.parse(await __browse(asked.href, JSON.stringify(options || {})));
}

function __isUrlAbsolute(address) {
    if (!address) return false;
    if (address.startsWith('//')) return true;
    const scheme = address.indexOf('://');
    return scheme !== -1 && address.includes('.') && address.indexOf(':') <= address.indexOf('/') && scheme < address.indexOf('.');
}

var __storage = {
    set(key, value, expires) {
        const until = expires instanceof Date ? expires.getTime() : expires;
        __storageSet(String(key), JSON.stringify({ created: new Date(), value, expires: until }));
    },
    get(key, raw) {
        const kept = __storageGet(String(key));
        if (kept == null) return undefined;
        const item = JSON.parse(kept);
        if (item.expires && Date.now() > item.expires) {
            this.delete(key);
            return undefined;
        }
        return raw ? item : item.value;
    },
    delete(key) { __storageDelete(String(key)); },
    clearAll() { this.getAllKeys().forEach(key => this.delete(key)); },
    getAllKeys() { return JSON.parse(__storageKeys()); }
};

// AES in Galois/Counter Mode, as the function of @noble/ciphers LNReader gives: the tag ends the encrypted octets.
function __gcm(key, nonce, aad) {
    const run = encrypts => octets => __octets(__aesGcm(encrypts, __octets(key), __octets(nonce), __octets(aad), __octets(octets)));
    return { encrypt: run(true), decrypt: run(false) };
}

// Each module is made on its first use.
var __modules = {
    'cheerio': () => ({ load: __realCheerio.load }),
    'htmlparser2': () => ({ Parser: __realParser }),
    'dayjs': () => { dayjs.extend(dayjs_plugin_localizedFormat); return dayjs; },
    'protobufjs': () => protobuf,
    'urlencode': () => ({
        encode: (text, charset) => charset ? __percent(String(text), String(charset)) : encodeURIComponent(text),
        decode: (text, charset) => __unescape(String(text), charset)
    }),
    '@libs/novelStatus': () => ({ NovelStatus: __novelStatus }),
    '@libs/pluginError': () => __pluginErrorModule,
    '@libs/fetch': () => ({
        fetchApi: __fetchApi, fetchText: __fetchText, fetchProto: __fetchProto, fetchViaWebview: __fetchViaWebview
    }),
    '@libs/isAbsoluteUrl': () => ({ isUrlAbsolute: __isUrlAbsolute }),
    '@libs/filterInputs': () => ({
        FilterTypes: {
            TextInput: 'Text', Picker: 'Picker', CheckboxGroup: 'Checkbox', Switch: 'Switch',
            ExcludableCheckboxGroup: 'XCheckbox', MultiText: 'MultiText'
        }
    }),
    '@libs/defaultCover': () => ({ defaultCover: __defaultCover }),
    '@/types/constants': () => ({ NovelStatus: __novelStatus, PluginError: __pluginErrorModule.PluginError }),
    '@libs/aes': () => ({ gcm: __gcm }),
    '@libs/utils': () => ({
        utf8ToBytes: text => __encode(String(text)), bytesToUtf8: octets => __decode(__octets(octets), 'utf-8')
    }),
    // What a site keeps in the browser: nothing, as in LNReader before the member opened the site there.
    '@libs/storage': () => ({
        storage: __storage, localStorage: { get: () => undefined }, sessionStorage: { get: () => undefined }
    })
};

var __defaultCover = 'https://github.com/lnreader/lnreader-plugins/blob/master/public/static/coverNotAvailable.webp?raw=true';

function __require(name) {
    const module = __modules[name];
    return module && (module.made ??= module());
}
