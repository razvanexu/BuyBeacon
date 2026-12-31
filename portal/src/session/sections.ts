export interface Section {
  key: 'admin' | 'firma'
  title: string
  path: string
  loginPath: string
  checkPath: string
  forgottenPasswordPath?: string
}

export const ADMIN: Section = {
  key: 'admin',
  title: 'Administrare',
  path: '/admin',
  loginPath: '/auth/login',
  checkPath: '/admin/settings',
}

export const COMPANY: Section = {
  key: 'firma',
  title: 'Portal pentru firme',
  path: '/firma',
  loginPath: '/company/auth/login',
  checkPath: '/company/me',
  forgottenPasswordPath: '/firma/parola-uitata',
}
