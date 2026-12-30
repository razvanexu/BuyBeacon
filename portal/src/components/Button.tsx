import type { ComponentProps } from 'react'

interface ButtonProps extends ComponentProps<'button'> {
  look?: 'main' | 'plain' | 'danger'
}

export function Button({ look = 'plain', type = 'button', ...props }: ButtonProps) {
  return <button {...props} type={type} className={`button button-${look}`} />
}
