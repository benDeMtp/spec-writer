/**
 * 031 (research R7) : le filtre « Sprint en cours », gardé pour l'onglet du navigateur et par projet,
 * commun aux deux onglets de la page Stories.
 */
function key(projectId: string): string {
  return `sw-sprint-filtre:${projectId}`;
}

export function sprintFilter(projectId: string): boolean {
  try {
    return sessionStorage.getItem(key(projectId)) === 'true';
  } catch {
    return false;
  }
}

export function setSprintFilter(projectId: string, on: boolean): void {
  try {
    sessionStorage.setItem(key(projectId), String(on));
  } catch {
    // stockage indisponible : le choix vaut pour la page ouverte
  }
}
