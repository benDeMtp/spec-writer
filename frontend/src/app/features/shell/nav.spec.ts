import { activeEntry } from './nav';

describe('activeEntry', () => {
  it.each([
    ['/', 'home'],
    ['/conversation', 'conversation'],
    ['/conversations/c1', 'conversation'],
    ['/stories', 'stories'],
    ['/stories/tickets', 'stories'],
    ['/sessions/s1', 'stories'],
    ['/sessions/s1/versions/2?discussion=1', 'stories'],
    ['/nouveau', 'stories'],
    ['/jira/FACT-1', 'stories'],
    ['/projet/connaissance', 'knowledge'],
    ['/projet/connaissance/adr', 'knowledge'],
    ['/projet/reglages#jira', 'project-settings'],
    ['/projets', 'projects'],
    ['/projets/p1/contexte', 'projects'],
    ['/configuration?raison=copilot', 'configuration'],
    ['/journal', 'journal'],
  ])('%s → %s', (path, entry) => {
    expect(activeEntry(path)).toBe(entry);
  });

  it.each(['/inconnu', '/sessionsx', '/projetx', '/conversations', '/storiesx'])(
    '%s → aucune entrée',
    (path) => {
      expect(activeEntry(path)).toBeNull();
    },
  );
});
