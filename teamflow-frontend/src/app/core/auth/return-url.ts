const DEFAULT_URL = '/dashboard';

const AUTH_PAGES = /^\/(login|register)(\/|\?|#|$)/;

const CONTROL_CHARS = /[\u0000-\u001f\u007f]/;

export function safeReturnUrl(raw: string |null | undefined): string {
    if (!raw || !raw.startsWith('/') || raw.startsWith('//') || raw.includes('\\')){
        return DEFAULT_URL;
    }
    if(CONTROL_CHARS.test(raw) || AUTH_PAGES.test(raw)) {
        return DEFAULT_URL;
    }
    return raw;
}