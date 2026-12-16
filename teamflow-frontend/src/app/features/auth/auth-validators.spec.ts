import { FormControl, FormGroup } from '@angular/forms';

import { matchesSibling, notBlank, utf8MaxBytes } from './auth-validators';

describe('notBlank', () => {
  it.each(['', '   ', '\t\n'])('rejects %j as required', (value) => {
    expect(notBlank(new FormControl(value))).toEqual({ required: true });
  });

  it('accepts real text', () => {
    expect(notBlank(new FormControl(' Alice '))).toBeNull();
  });
});

describe('utf8MaxBytes', () => {
  const validate = utf8MaxBytes(72);

  it('accepts 72 ASCII characters', () => {
    expect(validate(new FormControl('a'.repeat(72)))).toBeNull();
  });

  it('rejects 73 ASCII characters', () => {
    expect(validate(new FormControl('a'.repeat(73)))).toEqual({ utf8MaxBytes: { max: 72, actual: 73 } });
  });

  it('counts accented characters as 2 bytes: 36 are accepted', () => {
    expect(validate(new FormControl('é'.repeat(36)))).toBeNull();
  });

  it('counts accented characters as 2 bytes: 37 are rejected', () => {
    expect(validate(new FormControl('é'.repeat(37)))).toEqual({ utf8MaxBytes: { max: 72, actual: 74 } });
  });

  it('accepts an empty value (required is another validator\'s job)', () => {
    expect(validate(new FormControl(''))).toBeNull();
  });
});

describe('matchesSibling', () => {
  const buildGroup = () =>
    new FormGroup({
      password: new FormControl(''),
      confirm: new FormControl('', matchesSibling('password')),
    });

  it('flags a value different from the sibling', () => {
    const group = buildGroup();
    group.controls.password.setValue('abc');
    group.controls.confirm.setValue('abd');

    expect(group.controls.confirm.hasError('mismatch')).toBe(true);
  });

  it('accepts an identical value', () => {
    const group = buildGroup();
    group.controls.password.setValue('abc');
    group.controls.confirm.setValue('abc');

    expect(group.controls.confirm.hasError('mismatch')).toBe(false);
  });
});