import { Component, effect, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';

import { AuthService } from './core/auth/auth.service';
import { Header } from './core/layout/header/header';

@Component({
  imports: [RouterOutlet, Header],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  constructor() {
    // effect() se ré-exécute chaque fois qu'un signal lu dedans change. Ici : dès que la
    // session expire en cours d'utilisation (refresh refusé), on renvoie vers la page de
    // connexion en gardant la page actuelle comme returnUrl.
    effect(() => {
      if (this.auth.sessionExpired()) {
        void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
      }
    });
  }
}