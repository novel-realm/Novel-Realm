import { Download04Icon } from '@hugeicons/core-free-icons'
import { render } from '@testing-library/react'
import { expect, it } from 'vitest'
import { Icon } from '@/components/icon/ui/icon'

it('stays silent for a screen reader, which reads the text beside it', () => {
  const { container } = render(<Icon icon={Download04Icon} />)

  expect(container.innerHTML).toMatch(/^<svg[^>]* aria-hidden="true"/)
})
