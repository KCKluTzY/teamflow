import { Component, inject } from '@angular/core';

import { AuthService } from '../../../core/auth/auth.service';
import { ApiStatusCard } from '../../../shared/api-status-card/api-status-card';


@Component({
  selector: 'app-dashboard',
  imports: [ApiStatusCard],
  styleUrl: './dashboard.scss',
  templateUrl: './dashboard.html',
})
export class Dashboard {
  protected readonly auth = inject(AuthService);
}
