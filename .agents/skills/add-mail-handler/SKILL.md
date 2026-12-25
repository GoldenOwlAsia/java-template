---
name: add-mail-handler
description: >-
  Adds a Thymeleaf email in the email feature (MailTemplate enum entry,
  MailService method, template HTML, AttributeConstant keys, mail event +
  UserMailDispatcher). Use when the user asks for a new email/mail template,
  verification mail, welcome mail, or notification email.
---

# Add a mail

Follow the existing pair: `MailTemplate.VERIFY_USER` / `sendVerifyUserMail` and `MailTemplate.WELCOME` / `sendWelcomeMail`.

## Steps

1. Mail DTO under `email/dto/` as a `record` with Lombok `@Builder` (see `VerifyUserMailDTO`).
2. Template variable keys in `AttributeConstant`.
3. Add an entry to `email.constant.MailTemplate`: subject + template file name.
4. HTML under `src/main/resources/templates/email/<name>-mail-template.html`. Inline CSS only, web-safe fonts, no external stylesheets (mail clients block them).
5. `MailService` method + `MailServiceImpl`: build a Thymeleaf `Context` from the DTO and call the private `send(recipient, MailTemplate, context)`. It throws `MailException` on failure; do not catch it there.
6. Event record under `user.event` (or the owning feature) with a static `of(entity)` that snapshots fields. Publish it from the **service** inside the transaction (`eventPublisher.publishEvent(...)`), right where the mail is intended.
7. Handle it in `UserMailDispatcher` with `@Async` + `@TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true)`; catch and `warn` there so SMTP failures never affect the business flow.

## Do not

- Send mail from controllers, or call `MailService` directly inside a transaction.
- Publish mail events from JPA entity callbacks (`@PostPersist` / `@PostUpdate`): it hides side effects in persistence.
- Fail the business transaction because SMTP failed.
- Log credentials or full rendered HTML.
