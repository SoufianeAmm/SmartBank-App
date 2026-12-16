import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

/**
 * Page d'attente pour les écrans pas encore livrés par les équipes (routing posé
 * par le lead frontend, écran à venir par l'équipe du microservice concerné).
 * data.label et data.team (app.routes.ts) alimentent la page.
 */
@Component({
  selector: 'app-placeholder',
  imports: [RouterLink],
  template: `
    <section class="page">
      <h1>{{ label }}</h1>
      <div class="card placeholder-card">
        <h3>Écran en préparation</h3>
        <p>
          Cette page sera réalisée par l'équipe <strong>{{ team }}</strong
          >. Le routing, le guard par rôle et le squelette applicatif sont déjà en place —
          il suffit de remplacer ce composant dans <code>app.routes.ts</code>.
        </p>
        <a routerLink="/" class="link">Retour au tableau de bord</a>
      </div>
    </section>
  `,
})
export class Placeholder {
  protected readonly label: string =
    inject(ActivatedRoute).snapshot.data['label'] ?? 'Écran SmartBank';
  protected readonly team: string =
    inject(ActivatedRoute).snapshot.data['team'] ?? 'du microservice concerné';
}
