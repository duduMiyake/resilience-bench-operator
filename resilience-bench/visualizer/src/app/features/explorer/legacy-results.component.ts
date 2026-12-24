import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { TableModule } from 'primeng/table';
import { NormalizedObjective, NormalizedResult } from '../../core/models/visualizer.models';
import { RunEvaluationService } from '../../core/services/run-evaluation.service';

@Component({
  selector: 'app-legacy-results',
  imports: [TableModule],
  template: `
    <section class="legacy-panel">
      @if (ranking(); as ranked) {
        <h2 class="section-heading">Configuration Ranking</h2>
        <p>Objective: {{ objectiveLabel() }}. Higher scores rank first.</p>
        <p-table [value]="ranked" [scrollable]="true" [paginator]="ranked.length > 20" [rows]="20" styleClass="p-datatable-sm">
          <ng-template #header>
            <tr><th>Rank</th><th>Objective score</th><th>Scenario</th><th>Scenarios evaluated</th><th>Configuration</th></tr>
          </ng-template>
          <ng-template #body let-entry>
            <tr class="configuration-rank-row">
              <td>{{ entry.rank ?? '—' }}</td>
              <td>{{ entry.score === undefined ? entry.reason : value(entry.score) }}</td>
              <td>{{ entry.results[0].scenario }}</td>
              <td>{{ entry.results.length }}</td>
              <td>{{ connectorSummary(entry.results[0]) }}</td>
            </tr>
          </ng-template>
          <ng-template #emptymessage>
            <tr><td colspan="5">No exhaustive results were found.</td></tr>
          </ng-template>
        </p-table>
      } @else if (results().length) {
        <h2 class="section-heading">Configurations and Results</h2>
        <p-table [value]="results()" [scrollable]="true" [paginator]="results().length > 20" [rows]="20" styleClass="p-datatable-sm">
          <ng-template #header>
            <tr>
              <th>Scenario</th>
              <th>Operational Context</th>
              <th>Success</th>
              <th>p95 (s)</th>
              <th>Configuration</th>
            </tr>
          </ng-template>
          <ng-template #body let-result>
            <tr>
              <td>{{ result.scenario }}</td>
              <td>{{ value(result.workloadUsers) }} users - {{ value(result.faultPercentage) }}% fault</td>
              <td>{{ value(result.checkoutSuccessRate) }}</td>
              <td>{{ value(result.iterationDurationP95) }}</td>
              <td>{{ connectorSummary(result) }}</td>
            </tr>
          </ng-template>
        </p-table>
      } @else {
        <div class="empty-state">No exhaustive results were found.</div>
      }
    </section>
  `,
  styles: `
    .legacy-panel { padding: 1rem; border: 1px solid var(--rb-border); border-radius: 6px; background: var(--rb-surface); }
    .legacy-panel h2 { margin-bottom: 0.8rem; }
    td { max-width: 420px; overflow-wrap: anywhere; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LegacyResultsComponent {
  private readonly evaluation = inject(RunEvaluationService);

  readonly results = input.required<NormalizedResult[]>();
  readonly objective = input<NormalizedObjective>();
  readonly ranking = computed(() => {
    const objective = this.objective();
    return objective?.format.toLowerCase() === 'structured'
      ? this.evaluation.rankConfigurations(this.results(), objective)
      : undefined;
  });
  readonly objectiveLabel = computed(() =>
    this.objective()?.metrics.map((metric) => metric.name).join(', '),
  );

  value(value?: number): string {
    return value === undefined ? '-' : new Intl.NumberFormat('en-US', { maximumFractionDigits: 5 }).format(value);
  }

  connectorSummary(result: NormalizedResult): string {
    if (!result.connectors.length) {
      return '-';
    }
    return result.connectors
      .map((value) => {
        if (typeof value !== 'object' || value === null) {
          return String(value);
        }
        const connector = value as Record<string, unknown>;
        const name = connector['name'] ?? 'connector';
        const source = connector['source'] ?? '-';
        const destination = connector['destination'] ?? '-';
        return `${name}: ${source} -> ${destination}`;
      })
      .join(', ');
  }
}
