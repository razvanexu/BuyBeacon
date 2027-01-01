import 'dart:async';
import 'dart:io';

import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/services/guest_limit_exception.dart';
import 'package:buy_beacon/services/location_unavailable_exception.dart';
import 'package:buy_beacon/services/store_choice_exceptions.dart';
import 'package:buy_beacon/utils/product_count.dart';
import 'package:http/http.dart' as http;

const String _genericMessage = 'Ceva nu a mers. Încearcă din nou.';

String errorMessage(Object error) {
  return switch (error) {
    ApiException(:final code) => _messageForCode(code),
    GuestLimitException(:final maxProducts) =>
      'Fără cont poți avea cel mult ${productCount(maxProducts)}. '
          'Conectează-te ca să adaugi mai multe.',
    ProductAddedWithoutStoreException(:final cause) =>
      'Produsul a fost adăugat la „Orice magazin”, nu la magazinul ales. ${errorMessage(cause)}',
    ProductsPartlyMovedException(:final moved, :final total, :final cause) =>
      'Mutate: $moved din $total. ${errorMessage(cause)}',
    LocationUnavailableException() => 'Nu știm încă unde ești. Încearcă din nou.',
    TimeoutException() => 'Serverul nu răspunde. Încearcă din nou.',
    SocketException() ||
    http.ClientException() => 'Nu s-a putut face legătura cu serverul. Verifică internetul.',
    _ => _genericMessage,
  };
}

String _messageForCode(String? code) {
  return switch (code) {
    'CREDENTIALS_REQUIRED' => 'Completează emailul și parola.',
    'INVALID_EMAIL' => 'Adresa de email nu este validă.',
    'PASSWORD_TOO_SHORT' => 'Parola trebuie să aibă cel puțin 8 caractere.',
    'PASSWORD_TOO_LONG' => 'Parola este prea lungă.',
    'PASSWORD_UNCHANGED' => 'Parola nouă trebuie să fie diferită de cea actuală.',
    'WRONG_CURRENT_PASSWORD' => 'Parola actuală este greșită.',
    'INVALID_CREDENTIALS' => 'Email sau parolă greșită.',
    'ACCOUNT_DISABLED' => 'Contul este dezactivat.',
    'EMAIL_ALREADY_USED' => 'Emailul este deja folosit.',
    ApiException.emailNotConfirmed => 'Confirmă mai întâi adresa de email.',
    ApiException.emailUnavailable => 'Emailul nu a putut fi trimis. Încearcă mai târziu.',
    ApiException.featureDisabled => 'Funcția de emailuri nu este disponibilă momentan.',
    'INVALID_CODE' => 'Codul nu este valid. Verifică-l sau solicită unul nou.',
    'CODE_EXPIRED' => 'Codul a expirat. Solicită unul nou.',
    'TOO_MANY_ATTEMPTS' => 'Prea multe încercări. Încearcă mai târziu.',
    ApiException.productAlreadyInList => 'Produsul este deja în listă.',
    ApiException.productNotFound => 'Produsul nu mai este în listă.',
    ApiException.productNameRequired => 'Scrie numele produsului.',
    'SHOP_DETAILS_UNAVAILABLE' => 'Magazinul nu poate fi salvat acum. Încearcă mai târziu.',
    'SHOP_NOT_FOUND' => 'Magazinul nu mai poate fi ales. Alege altul.',
    'CHAIN_NOT_FOUND' => 'Lanțul nu mai poate fi ales. Alege altul.',
    'UNKNOWN_CATEGORY' => 'Alege altă categorie.',
    'PRODUCT_NAME_TOO_LONG' => 'Numele produsului este prea lung.',
    ApiException.productLimitExceeded => 'Ai atins numărul maxim de produse.',
    ApiException.loginRequired => 'Sesiunea a expirat. Conectează-te din nou.',
    _ => _genericMessage,
  };
}
