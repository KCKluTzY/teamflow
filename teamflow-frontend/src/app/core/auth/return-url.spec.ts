import { safeReturnUrl } from './return-url';

describe('safeReturnUrl', () => {
  it.each(['/projects/1', '/projects/1?tab=members#top', '/dashboard'])('keeps the internal path %s', (url) => {
    expect(safeReturnUrl(url)).toBe(url);
  });

  it.each([null, undefined, ''])('falls back to the dashboard for %j', (value) => {
    expect(safeReturnUrl(value)).toBe('/dashboard');
  });

  it.each([
    'https://evil.example/x', 
    '//evil.example', 
    '/\\evil.example', 
    'dashboard', 
    '/login',
    '/register?x=1', 
    '/a\tb', 
  ])('rejects %j', (url) => {
    expect(safeReturnUrl(url)).toBe('/dashboard');
  });
});