# yorkshire-golf

Web based tracker for Yorkshire Golf

# Copilot Instructions

For consistent naming of pages/sections and guidance for the `scripts` Course Audit tool, see [.github/copilot-instructions.md](.github/copilot-instructions.md).

# Data Store

Managed as resouces:

* `courses.csv` contains the list of yorkshire courses
* `course-records.csv` contains the list of played courses. fk into the courses list

# Build

Requires:

* Java 25
* Maven

```shell
./mvnw clean package
```

# Release

```shell
./mvnw versions:set -DremoveSnapshot=true -DprocessAllModules=true -DgenerateBackupPoms=false

./mvnw clean package 

./mvnw docker:push
```

# Deploy

Build the Docker image:

```shell
deploy4j deploy --version=0.0.15
```

# Post-Deploy

```shell
./mvnw versions:set -DnextSnapshot=true -DprocessAllModules=true -DgenerateBackupPoms=false
```

# Usage

Go to https://www.yorkshiregolf.life

# Analytics

The shared page template loads the self-hosted Homelab Analytics tracker from
`https://analytics.rebelcraft.dev/tracker.js` with the site's public key. It sends
the page path, referring hostname, timezone, device type and browser. The tracker
uses no cookies or persistent browser identifiers and honors Do Not Track. Essential
session cookies remain separate from analytics.

## Analytics deployment and rollback

The public pages observed before this migration still loaded both previous analytics
providers. Their markup matched release `v0.0.23`, and the latest successful release
workflow preceded the subsequent removal of the older provider. This indicates
release lag but does not prove which image is running. Before cutover, the deployment
owner must verify the live image/version and routing for both hostnames.

Before deploying, obtain owner approval of the privacy wording; verify that the
analytics service is healthy, the public site key is correct, and both
`yorkshiregolf.life` and `www.yorkshiregolf.life` are approved in its dashboard.
Deploy through the existing release workflow only after separate authorization.

After deployment, inspect both hostnames in a browser. Confirm each page loads the
self-hosted script once and neither previous provider, and that a page load and
normal navigation generate successful collection requests and corresponding
dashboard pageviews. With Do Not Track enabled, confirm no collection request is
sent. Use test activity without publishing personal data.

If analytics must be rolled back, release a corrective build with the tracker removed
and verify both hostnames again. Do not restore an older image that would re-enable
the previous providers. If the application itself must be rolled back, use or create
a compatible tracker-free build of the required revision instead.

# Course Audit

Run from repo root:

```shell
jbang scripts/CourseAudit.java
```

By default, closed courses are hidden.

To include closed courses for editing:

```shell
jbang scripts/CourseAudit.java --show-closed
```


# Useful References

https://www.chartjs.org/docs/latest/samples/other-charts/multi-series-pie.html
https://stackoverflow.com/questions/20966817/how-to-add-text-inside-the-doughnut-chart-using-chart-js

# Federated login — Phase 1

## Existing authentication architecture

The application is a single Maven module using Java 25, Spring Boot 4.0.3 and
Spring Security 7.0.3. Spring MVC controllers render j2html views. JDBC repositories
use a file-backed H2 database; Liquibase applies additive YAML changelogs at startup.
There is no separate identity service.

Existing accounts have a numeric `golf_user.id`, unique email, BCrypt password,
generated public `tracker_id`, role and lockout counters. There is no separate
public username to collect. Rounds reference the numeric user ID; public Challenge
Tracker URLs use the tracker ID. Registration, form login, POST logout and
hashed, expiring password-reset tokens remain available. Successful login returns
to `/challenge`. Browser actions use Spring Security CSRF protection.

External identities are separate from local accounts: only the provider and its
opaque, case-sensitive subject identify a provider login. Matching emails never
merge accounts. To use a provider with an existing account, sign in to that account
first and explicitly link the provider. Existing IDs, tracker URLs and round
ownership must not change. Provider-only accounts do not need an email or password.

Local login continues to identify existing accounts by email; federated sessions
instead carry the local numeric user ID, not provider claims. The identity table
stores no names, emails, pictures or provider tokens. OAuth authorized clients
are not retained for API access or refresh.
Provider buttons use locally served artwork, not third-party scripts or remote
logo requests. Asset attribution and licensing accompany the artwork.

## Configuration

All providers default to disabled and can be enabled independently. Supply the
following environment variables through the existing deployment environment:

| Provider | Enable flag | Client ID | Client secret |
| --- | --- | --- | --- |
| Google | `AUTH_GOOGLE_ENABLED=true` | `AUTH_GOOGLE_CLIENT_ID` | `AUTH_GOOGLE_CLIENT_SECRET` |
| Apple | `AUTH_APPLE_ENABLED=true` | `AUTH_APPLE_CLIENT_ID` | `AUTH_APPLE_CLIENT_SECRET` |
| Facebook | `AUTH_FACEBOOK_ENABLED=true` | `AUTH_FACEBOOK_CLIENT_ID` | `AUTH_FACEBOOK_CLIENT_SECRET` |
| X | `AUTH_X_ENABLED=true` | `AUTH_X_CLIENT_ID` | `AUTH_X_CLIENT_SECRET` |

Facebook and Apple sign-in are currently disabled in the production deployment.
Facebook is not enabled because Yorkshire Golf Life does not have a registered
business, and Apple is not enabled because Apple Developer Program membership
costs £80 per year.
X sign-in is enabled in the production deployment; configure the corresponding
GitHub Actions secrets so the release workflow can inject its OAuth credentials.

Apple's secret is the signed JWT described below, not the downloaded private key.
An enabled provider requires both credentials; malformed configuration fails
startup without printing secret values. The underlying Spring properties are
`golf.auth.<provider>.enabled`, `.client-id` and `.client-secret`.
`APP_BASE_URL` supplies the trusted public origin used for callbacks: HTTPS in
production, or HTTP loopback for local Google/Facebook development where accepted
by the provider. Restart after changing credentials or enable flags.

Email/password registration is disabled by default and is not available on the
live site. To create a local test account for linking-provider tests, set
`AUTH_LOCAL_REGISTRATION_ENABLED=true` in the same local shell as
`APP_BASE_URL=http://localhost:8080`, then restart the app. The app rejects
enabling this option for non-loopback origins. Turn it off after testing.

Visit `/account` while signed in to manage sign-in methods. Local accounts confirm
changes using their current password. Accounts without a password first confirm
through a new authorization with an already-linked provider. Apple can reuse its
own SSO session; this is proof of control, not a guarantee of a new password prompt.
Linking starts a new provider authorization
flow; it does not replace another link or match accounts by email. Removing the
last usable sign-in method is rejected, including when other linked providers
are disabled. Sensitive operations are rate-limited.
Users can permanently delete their account and all recorded rounds from
Sign-in methods after confirming with their password or a linked provider.
Deletion removes the account data from the live database; backup copies, if any,
may remain under infrastructure retention processes.

## Provider console setup

Prefer separate applications and credentials for development/staging and production
where the provider supports them. Register the exact callback URL, including scheme,
host and path:

* Google: `https://yorkshiregolf.life/login/oauth2/code/google`
* Apple: `https://yorkshiregolf.life/login/oauth2/code/apple`
* Facebook: `https://yorkshiregolf.life/login/oauth2/code/facebook`
* X: `https://yorkshiregolf.life/login/oauth2/code/x`

If using `www` or a staging hostname, register that exact hostname instead and
set `APP_BASE_URL` consistently. Do not use wildcard callbacks or derive public
callbacks from an untrusted Host header.

**Google:** In [Google Auth Platform](https://console.cloud.google.com/auth/overview),
configure the consent screen, audience/test users and a Web application OAuth
client. Add the callback as an authorized redirect URI. Authentication needs only
the `openid` and `email` scopes, not Gmail, Contacts or other Google APIs. The
verified email claim is checked transiently to prevent a first-time Google sign-in
from creating a second account when that email already belongs to an existing
account; it is not stored from the Google profile. The member must sign in using
their existing method and link Google from Sign-in methods.

**Apple:** Follow Apple's
[web configuration guide](https://developer.apple.com/help/account/capabilities/configure-sign-in-with-apple-for-the-web/).
Enable Sign in with Apple for a primary App ID, associate a Services ID with it,
and configure the website domain and exact return URL. The Services ID is the
client ID. Create a Sign in with Apple key and use it to generate an ES256-signed
client-secret JWT with the Team ID, Key ID, Services ID and Apple audience,
following Apple's
[token documentation](https://developer.apple.com/documentation/signinwithapplerestapi/generate-and-validate-tokens).
Keep the signing key outside the repository. Client secrets expire after at most
six months; schedule rotation before expiry and replace the deployed secret.
Apple requires an eligible Apple Developer Program account, which can entail a
membership fee; this implementation does not remove that provider prerequisite.
Web return URLs require a real HTTPS domain, not localhost or an IP address.
Only `openid` is requested, avoiding name/email scopes. Apple uses a cross-site
`form_post` callback. Its exact POST callback is exempt from the application's
CSRF-token check, but must pass Spring Security's session-bound OAuth state and
OIDC nonce validation. Other browser POST actions retain CSRF protection.
When Apple is enabled, session cookies require `SameSite=None; Secure` so the
callback can recover its original session; otherwise cookies use `SameSite=Lax`.

**Facebook:** Create a suitable application in
[Meta for Developers](https://developers.facebook.com/apps/), enable Facebook
Login for the web, configure the site domain and production Valid OAuth Redirect
URI, and obtain the App ID and App Secret. Use the `AUTH_FACEBOOK_*` environment
variables for local testing and production secrets; never commit the credentials.
The same Meta app can serve local testing and production. In Development mode,
Meta automatically allows the localhost callback; the app uses
`http://localhost:8080/login/oauth2/code/facebook` locally.
Request `public_profile` and `email`. The Facebook email, when supplied, is
checked transiently to prevent accidental duplicate accounts; it is not stored
and never links accounts automatically. Only the application-scoped Facebook
user ID is stored. No name or profile photo is requested or stored. The public
privacy and data-deletion URLs are
`https://yorkshiregolf.life/privacy` and
`https://yorkshiregolf.life/data-deletion`. Keep Meta's app in Development mode
while testing. Before public login, make sure the deployed site is accessible to
reviewers, complete Meta's App Review requirements for public users, and switch
the app to Live only after approval.

**X:** In the [X Developer Portal](https://developer.x.com/en/portal/dashboard),
enable OAuth 2.0 for a Web App, configure the exact callback URL above, and set
the Client ID and Client Secret. The app requests `tweet.read` and `users.read`
for X's authenticated-user lookup; authorization uses PKCE and the profile
lookup stores only the X account ID.

Never place credentials, authorization codes, access/ID tokens, raw provider
responses or provider email addresses into logs, screenshots, support tickets or
source control. Disable HTTP wire/TRACE debugging in deployed environments and
avoid recording callback query strings in proxy/access logs.

Real-provider smoke tests require operator-supplied, non-production credentials
and provider-console configuration. Deterministic automated tests do not replace
these checks, provider approval or a review of current branding requirements.

## Automated verification

With Java 25 selected, run the focused authentication tests, then the full suite:

```shell
./mvnw test -Dtest=FederatedProvidersTest,FederatedSecurityTest,OidcProtocolTest,AccountActionGuardTest,ExternalIdentityServiceTest,UserRepositoryTest
./mvnw test
```

Protocol tests use a local mock provider and signed test ID tokens, not live
credentials. They exercise the real Spring Security callback processing,
including invalid token claims, nonce/state rejection and session rotation.

## Deployment and rollback checklist

* Back up the existing H2 database using the existing operational process before
  applying the migration. Test the migration against a copy first.
* Deploy initially with all providers disabled. Liquibase applies the additive
  identity mapping; retain all existing account data.
* Configure credentials through the deployment secret store, not tracked files.
  Deploy4j currently passes secrets listed under `env.secret` in its deployment
  configuration; add only the enabled providers' variable names there and supply
  their values through the existing secret mechanism.
* Production is behind Traefik, with TLS on `websecure` and HTTP redirected to
  HTTPS. Set `APP_BASE_URL=https://yorkshiregolf.life`; ensure the backend is not
  publicly reachable around the trusted proxy. Check external callback URLs and
  Secure, HttpOnly and SameSite session-cookie attributes in a browser.
* Enable and smoke-test providers individually on staging, then production:
  first login, repeat login, explicit linking to an existing account, rejection of
  an already-owned identity, cancellation, unlink protection and POST logout.
  Verify existing email/password login, password reset and round ownership.
* Monitor generic authentication failures and unexpected account creation without
  logging personal claims or tokens. Verify Apple secret rotation operationally.
* To roll back, disable the affected provider and redeploy/restart. Keep local
  email/password login available. Do not delete users or identity mappings.
* Before rolling back to an older application binary, assess compatibility with
  provider-only accounts whose email/password are absent. Prefer disabling
  providers over reverting the schema or deploying an incompatible binary.

Provider-only accounts have no email-based recovery unless a separate local login
method is deliberately added. Link another usable provider before losing access
to the only one. Recovery redesign, password retirement and deletion of existing
personal data are outside Phase 1.
