const KEY = 'novelrealm.admin.rail'

/** The rail with its words, or reduced to its icons. */
export type RailForm = 'whole' | 'icons'

/** How the rail was left on this browser. */
export function readRailForm(): RailForm {
  return localStorage.getItem(KEY) === 'icons' ? 'icons' : 'whole'
}

export function writeRailForm(form: RailForm): void {
  localStorage.setItem(KEY, form)
}
