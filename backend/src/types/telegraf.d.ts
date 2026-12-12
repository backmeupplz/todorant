import { DocumentType } from '@typegoose/typegoose'
import { User } from '@/models/user'
import I18N from 'telegraf-i18n'

// telegraf exports this class as Context; TS 5 only merges an augmentation into the original declaration
declare module 'telegraf/typings/context' {
  interface TelegrafContext {
    dbuser: DocumentType<User>
    i18n: I18N
  }
}
