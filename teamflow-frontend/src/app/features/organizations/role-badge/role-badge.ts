import { Component, input } from '@angular/core';

import { OrganizationRole, ROLE_LABELS } from '../organization.models';

@Component({
  selector: 'app-role-badge',
  host: { '[attr.data-role]': 'role()' },
  template: `
    <svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true">
      @switch (role()) {
        @case ('OWNER') {
          <path d="M3 7l5 4 4-7 4 7 5-4-2 12H5z" />
        }
        @case ('ADMIN') {
          <path d="M12 2l8 3v6c0 5-4 9-8 11-4-2-8-6-8-11V5z" />
        }
        @default {
          <path d="M12 3a4 4 0 110 8 4 4 0 010-8zM4 21c0-10 16-10 16 0z" />
        }
      }
    </svg>
    <span>{{ labels[role()] }}</span>
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: .4rem;
      padding: .35rem .8rem;
      border-radius: 999px;
      font-size: .8rem;
      font-weight: 600;
      white-space: nowrap;
    }

    svg {
      fill: none;
      stroke: currentColor;
      stroke-width: 1.8;
      stroke-linecap: round;
      stroke-linejoin: round;
      flex-shrink: 0;
    }

    :host([data-role='OWNER']) {
      background: #ece9fe;
      color: #4527a0;
    }

    :host([data-role='ADMIN']) {
      background: #ffedd5;
      color: #9a4a00;
    }

    :host([data-role='MEMBER']) {
      background: #eceef3;
      color: #454a5e;
    }
  `,
})
export class RoleBadge {
  readonly role = input.required<OrganizationRole>();
  protected readonly labels = ROLE_LABELS;
}