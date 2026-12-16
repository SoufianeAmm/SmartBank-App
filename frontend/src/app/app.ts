import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

/**
 * Racine de l'application : la coquille (navigation, badge, utilisateur) est fournie
 * par la route principale `Shell` (cf. app.routes.ts), les écrans s'affichent dessous.
 */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  template: '<router-outlet />',
})
export class App {}
