import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';

import { AuthService } from '../../auth/auth.service';

@Component({
  selector: 'app-header',
  imports: [MatButtonModule, MatMenuModule, RouterLink, RouterLinkActive],
  templateUrl: './header.html',
  styleUrl: './header.scss',
})
export class Header {
  // protected : lisible depuis le template, invisible de l'extérieur du composant
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected logout(): void {
    // logout() ne renvoie jamais d'erreur et vide l'état local AVANT d'émettre : quand on
    // navigue, le guestGuard de /login voit déjà un visiteur anonyme.
    this.auth.logout().subscribe(() => void this.router.navigateByUrl('/login'));
  }
}