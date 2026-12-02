/** Entrées du menu (012, data-model.md). */
export type NavEntry =
  | 'home'
  | 'stories'
  | 'knowledge'
  | 'project-settings'
  | 'projects'
  | 'configuration'
  | 'journal';

/** Préfixes de chaque entrée : la page elle-même et ses pages filles (research.md R2). */
const PREFIXES: readonly (readonly [string, NavEntry])[] = [
  // 028 : la conversation n'est plus une entrée du menu, l'agent est dans le panneau de chaque écran
  // 027 : une seule liste des stories ; une story, sa spécification et un ticket Jira en relèvent
  ['/stories', 'stories'],
  ['/sessions', 'stories'],
  ['/nouveau', 'stories'],
  ['/jira', 'stories'],
  ['/projet/connaissance', 'knowledge'],
  ['/projet/reglages', 'project-settings'],
  ['/projets', 'projects'],
  ['/configuration', 'configuration'],
  ['/journal', 'journal'],
];

/** Entrée du menu marquée comme page courante pour une adresse, ou null. */
export function activeEntry(url: string): NavEntry | null {
  const path = url.split(/[?#]/)[0];
  if (path === '/') {
    return 'home';
  }
  for (const [prefix, entry] of PREFIXES) {
    if (
      prefix.endsWith('/')
        ? path.startsWith(prefix)
        : path === prefix || path.startsWith(prefix + '/')
    ) {
      return entry;
    }
  }
  return null;
}
