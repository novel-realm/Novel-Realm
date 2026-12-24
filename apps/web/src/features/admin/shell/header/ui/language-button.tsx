import { Tooltip } from '@/components/tooltip/ui/tooltip'
import { useLanguage } from '@/features/admin/space'
import { otherLanguage } from '@/lib/i18n/language.helpers'
import { HEADER_BUTTON } from '../constants/header.constants'

/** Each in its own words, for whoever does not read the language in use. */
const SWITCH_TO = { en: 'Switch to English', fr: 'Passer en français' } as const

export function LanguageButton() {
  const { language, switchLanguage } = useLanguage()
  const target = otherLanguage(language)

  return (
    <Tooltip label={SWITCH_TO[target]} side='bottom'>
      <button
        type='button'
        lang={target}
        aria-label={SWITCH_TO[target]}
        className={`${HEADER_BUTTON} text-xs font-semibold`}
        onClick={switchLanguage}
      >
        {target.toUpperCase()}
      </button>
    </Tooltip>
  )
}
