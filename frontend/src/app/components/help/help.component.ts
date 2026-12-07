import { LanguageService, TranslatePipe } from '../../core/i18n';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { HELP_SECTIONS } from './help-topics';
import { ARABIC_HELP } from '../../core/arabic-help';

@Component({
  selector: 'app-help',
  imports: [TranslatePipe, RouterLink],
  templateUrl: './help.component.html',
  styleUrl: './help.component.scss'
})
export class HelpComponent {
  private readonly language = inject(LanguageService);
  private readonly auth = inject(AuthService);
  readonly query = signal('');
  readonly category = signal('');
  readonly sections = computed(() => HELP_SECTIONS.map(section => ({
    ...section,
    topics: section.topics.filter(topic => {
      if (topic.access === 'admin') return this.auth.isFullAdmin();
      if (topic.access === 'supervisory') return this.auth.isAdmin();
      return true;
    }).map(topic => ({
      ...topic,
      title: this.helpText(topic.title),
      menu: this.language.translate(topic.menu),
      steps: topic.steps.map(step => this.helpText(step)),
      note: topic.note ? this.helpText(topic.note) : undefined
    }))
  })).filter(section => section.topics.length > 0));

  readonly searchTerms = computed(() => this.query().trim().toLowerCase().split(/\s+/).filter(Boolean));
  readonly results = computed(() => this.sections()
    .filter(section => !this.category() || section.id === this.category())
    .map(section => ({
      ...section,
      topics: section.topics.filter(topic => {
        const text = [section.title, topic.title, topic.menu, ...topic.steps, topic.note].join(' ').toLowerCase();
        return this.searchTerms().every(term => text.includes(term));
      })
    }))
    .filter(section => section.topics.length > 0));
  readonly resultCount = computed(() => this.results().reduce((count, section) => count + section.topics.length, 0));

  private helpText(text: string): string {
    return this.language.language() === 'ar' ? (ARABIC_HELP[text] ?? this.language.translate(text)) : text;
  }
}
