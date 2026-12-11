import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { routes } from './app.routes';
import { AuthService } from './core/auth/auth.service';
import { authInterceptor } from './core/auth/auth.interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor])),
    // Exécuté AVANT l'affichage de l'application : Angular attend la fin de la promesse.
    // Ainsi, quand le premier écran (et plus tard les guards) s'affiche, on sait déjà si
    // l'utilisateur est connecté, sans clignotement "page de login puis redirection".
    provideAppInitializer(() => firstValueFrom(inject(AuthService).restoreSession())),
  ],
};