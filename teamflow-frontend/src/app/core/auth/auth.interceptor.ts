import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, catchError, of, switchMap, throwError } from 'rxjs';

import { AuthService } from './auth.service';

/** Une requête est immuable : on en fabrique une copie avec l'en-tête Authorization. */
function withBearer(request: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
  return request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}

/**
 * 1. Ajoute "Authorization: Bearer <access token>" aux appels vers NOTRE API.
 * 2. Si l'API répond 401 (access token expiré), obtient un nouveau token via
 *    AuthService.refresh() et REJOUE la requête, une seule fois, de façon transparente
 *    pour le composant qui l'a émise.
 *
 * Exclusions : /api/auth/* (login, register, refresh, logout) n'utilise pas le Bearer, et
 * surtout ne doit JAMAIS déclencher de refresh (sinon boucle infinie sur /refresh lui-même) ;
 * tout ce qui n'est pas /api/ ne reçoit jamais notre token.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);

  const isApiCall = request.url.startsWith('/api/') && !request.url.startsWith('/api/auth/');
  if (!isApiCall) {
    return next(request);
  }

  // Pas de token = visiteur anonyme : un 401 est normal, il n'y a rien à rafraîchir.
  // Les guards (2b-3) s'occuperont de rediriger vers la page de connexion.
  const sentToken = auth.accessToken();
  if (!sentToken) {
    return next(request);
  }

  return next(withBearer(request, sentToken)).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }

      // Une autre requête a peut-être DÉJÀ rafraîchi le token pendant que celle-ci était en vol
      // (réponse 401 arrivée en retard) : le token courant diffère alors de celui qu'on a envoyé.
      // Inutile de refaire une rotation, on rejoue directement avec le token à jour.
      const currentToken = auth.accessToken();
      const freshToken$: Observable<string> =
        currentToken && currentToken !== sentToken ? of(currentToken) : auth.refresh();

      // Le rejeu est hors de ce catchError : un deuxième 401 est renvoyé tel quel au
      // composant, sans nouvelle tentative. Si refresh() échoue, son erreur passe aussi telle quelle.
      return freshToken$.pipe(switchMap((token) => next(withBearer(request, token))));
    }),
  );
};