import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export const PASSWORD_MIN_LENGTH = 8;
export const PASSWORD_MAX_BYTES = 72;

export const notBlank: ValidatorFn = (control: AbstractControl): ValidationErrors | null => 
    String(control.value ?? '').trim().length ===0 ? { required: true } : null;

export function utf8MaxBytes(max: number): ValidatorFn {
    return(control: AbstractControl): ValidationErrors | null => {
        const actual = new TextEncoder().encode(String(control.value ?? '')).length;
        return actual > max ? { utf8MaxBytes: { max, actual} }: null;
    };
}

export function matchesSibling(siblingName: string): ValidatorFn {
    return ( control: AbstractControl): ValidationErrors | null => {
        const sibling = control.parent?.get(siblingName);
        return sibling && control.value != sibling.value ? { mismatch: true } : null;
    };
}