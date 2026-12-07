import { TranslatePipe } from '../../core/i18n';
import { DecimalPipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';

export interface ChartBar {
  label: string;
  value: number;
  display?: string;
  tone?: 'blue' | 'teal' | 'amber' | 'rose' | 'slate';
}

export function countBars<T, K>(records: readonly T[], keyOf: (record: T) => K,
    categories: ReadonlyArray<{ key: K; label: string; tone?: ChartBar['tone'] }>): ChartBar[] {
  const counts = new Map<K, number>();
  for (const record of records) {
    const key = keyOf(record);
    counts.set(key, (counts.get(key) ?? 0) + 1);
  }
  return categories.map(({ key, label, tone }) => ({ label, tone, value: counts.get(key) ?? 0 }));
}

@Component({
  selector: 'app-summary-chart',
  imports: [DecimalPipe, TranslatePipe],
  template: `
    @if (bars().some(positive)) {
      <figure class="summary-chart">
        <figcaption>
          <strong>{{ title() | tr }}</strong>
          @if (context()) { <span>{{ context() | tr }}</span> }
        </figcaption>
        <ul>
          @for (bar of bars(); track bar.label) {
            <li>
              <div class="bar-text">
                <span>{{ bar.label | tr }}</span>
                <strong>{{ bar.display ?? (bar.value | number:'1.0-2') }}</strong>
              </div>
              <div class="bar-track" aria-hidden="true">
                <span [attr.data-tone]="bar.tone" [style.width.%]="bar.value / max() * 100"></span>
              </div>
            </li>
          }
        </ul>
      </figure>
    }
  `,
  styleUrl: './summary-chart.component.scss'
})
export class SummaryChartComponent {
  readonly title = input.required<string>();
  readonly context = input('');
  readonly bars = input.required<readonly ChartBar[]>();
  protected readonly positive = (bar: ChartBar) => bar.value > 0;
  protected readonly max = computed(() => Math.max(1, ...this.bars().map(bar => bar.value)));
}
