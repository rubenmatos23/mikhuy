# Mikhuy — MVP Product Spec

Exported from the shared spec doc on 2026-11-13. The doc is the source of truth; update this file when the doc changes. (Earlier working title: "World Kitchen Conquest".)

## Overview

The MVP lets a player conquer countries on a world map by cooking one of their typical dishes, photographing it, and earning an AI score and badges.

**Pitch:** Travel the world from your kitchen. Pick a country, cook its dish, snap it, and claim the territory.

**MVP goals**

- Prove the core loop is fun: players complete a first conquest and come back for a second.
- Ship on Android and iOS from one shared Compose Multiplatform codebase, screens included.
- Build user profiles and accounts so that rivalry and paid features can be added later without rework.

**Non-goals for the MVP**

- No friends, rivalry, or leaderboards.
- No payments or subscriptions. The app is free while we learn.
- No user-generated recipes. All recipes are curated by us.

## Target users

The primary player is a curious home cook, 20 to 40 years old, who wants a reason to try new food and enjoys collecting progress.

| Persona | Who they are | What they want from the app |
| --- | --- | --- |
| The explorer | Cooks a few times a week, bored of the same recipes | Ideas from new cuisines and a map that shows their progress |
| The collector | Loves badges, streaks and completing sets | Clear goals: conquer a continent, unlock every badge |
| The beginner | Rarely cooks, a bit intimidated | Easy dishes first, simple steps, encouraging feedback |
| The expat | Lives abroad, misses home food and likes to share it | Authentic dishes from home and from new neighbours |

The beginner shapes the difficulty levels; the collector shapes badges and, later, the paid features.

## Core game loop

Pick a country on the world map → choose one of its 5 dishes → cook it with the step-by-step guide → take a photo in the app → AI scores it (0 to 100, plus a tip) → score 50+?
- yes → dish counted; all 5 dishes counted = country conquered → next dish
- no → tip, try again (back to cooking)

One evening of cooking should give one visible win: a country one step closer and one more progress dot. A low score never blocks the player; it gives a tip and an invitation to try again.

## MVP features

The MVP has six features; each one serves the core loop above.

### 1. World map

- The game runs in landscape only, on a dark night-indigo theme ("Andean Fiesta" palette: saffron for rewards and the main action, magenta for selection, teal for progress). The map supports pinch to zoom, drag to pan, double-tap to zoom in, and +/− buttons. Countries show one of four states: locked (no recipes yet) in dim indigo; not started with no fill, only the border visible so the country stays recognisable; in progress (1 to 4 dishes cooked) in teal; conquered (all 5 cooked) in saffron gold, so finished countries stand out most.
- When a country is selected, its border turns magenta and a badge of 5 dots shows how many dishes are cooked, all 5 filled once conquered. The top bar shows overall progress, for example "12 of 30 countries", and a settings button that opens the account. The bottom bar stays empty in the MVP, reserved for rivalry and challenges.
- A continent filter and search by country name.

### 2. Country and dish selection

- Tapping a country shrinks the map to the left and slides in a panel from the right with the country's 5 dishes, top to bottom. Tapping a dish opens its dish detail screen (about, history, ingredients, "Start cooking").
- Each dish shows a photo, difficulty (easy, medium, hard), total time and servings.
- Every country has exactly 5 dishes. The country is conquered when all 5 have been cooked.

### 3. Recipe and cook mode

- Ingredient list with adjustable servings and metric or imperial units.
- Step-by-step cook mode: one step per screen, large text, screen stays awake, built-in timers.
- Notes on hard-to-find ingredients and possible substitutes.

### 4. Photo and AI scoring

- At the end of cook mode the player must take the photo with the in-app camera. There is no upload from the gallery. After scoring, the player can save the photo to their phone or share it.
- The AI returns a score from 0 to 100, split into three parts: resemblance to the dish, presentation, and visible doneness.
- It adds one compliment and one tip, in a friendly tone. The score never claims to judge taste.
- If the photo is not food, or clearly not the chosen dish, the AI asks for a retake instead of scoring.
- A score of 50 or more counts the dish as cooked. A lower score still counts as an attempt and gives a tip, and the player can cook it again.

### 5. Badges and progress

- Badges for milestones: first conquest, first dish from each continent, 5, 10 and 25 countries, a full continent, a score of 90+, a hard dish, a 4-week cooking streak.
- A badge unlock screen with a short animation, and a share card for social media.

### 6. Onboarding

- Three short screens explaining the loop, then sign-in.
- A suggested first country with an easy dish, to get the first win within one evening.

## User profile and accounts

The profile is built in the MVP with the fields and hooks that later paid features need, so monetization becomes switching features on, not rebuilding.

### In the MVP

| Area | What the player sees | Why it matters later |
| --- | --- | --- |
| Account | Sign in with Google or Apple, or email. Unique username. | Rivalry needs real identities; purchases attach to the account, not the device |
| Profile card | Avatar, username, home country flag, chef level, member since | The card becomes what rivals see and what premium cosmetics decorate |
| Chef level and XP | XP for each dish, more for harder dishes and higher scores | A progression system to sell boosts or cosmetics around later |
| Passport | All conquered countries, with mastery level and best score | Shareable; a natural place for a premium "passport book" |
| Dish gallery | Every dish photo with its score and date | Drives storage cost; free tier can be limited later |
| Badge collection | Earned badges plus locked silhouettes of the rest | Seasonal and premium badge sets slot in here |
| Stats | Countries, dishes cooked, average score, streak | Premium could add deeper stats |
| Preferences | Diet filters (vegetarian, no pork, etc.), units, language, skill level | Personalised dish suggestions; premium meal planning |
| Privacy | Profile public or private, delete account, export my data | Required by GDPR and both app stores |

### Built in now, switched on later

- **Entitlement field:** each account has a plan (free, or premium later) and a list of unlocked packs. Features check this field, so a paywall needs no data migration.
- **Usage counters:** the backend counts AI scorings per player per month. This allows a later free limit, for example a set number of scorings a month.
- **Content packs:** every country and dish belongs to a pack. In the MVP all packs are free; later some packs (regional deep dives, chef collaborations) can be paid.
- **Friend-ready profile:** a public profile ID and a privacy setting exist from day one, so rivalry can be added without changing accounts.

### Monetization options this enables

- Premium subscription: unlimited AI scorings, detailed feedback, deeper stats, premium badge sets, ad-free.
- Paid content packs: extra dishes or regions.
- Cosmetics: map themes, profile frames, conquest colours.
- Rivalry features in a premium tier: private leagues, head-to-head challenges.
- Partnerships later: ingredient shops or cookware brands linked from recipes.

## Content scope

Launch with 30 countries and 5 dishes each (150 recipes), with every continent represented; add countries in monthly drops after launch.

- Mix per country: at least one easy dish, so a beginner can conquer every country.
- A suggested start: Peru, Czech Republic, Mexico, Italy, Japan, India, Thailand, Morocco, Nigeria, Brazil, among others. The final list is an open question.
- Every recipe is cooked and photographed by us or a tester before release. The reference photos also help the AI judge resemblance.
- Recipes live in the backend, not inside the app, so new countries ship without an app update.

### Recipe data model

| Field | Example |
| --- | --- |
| Country, dish name, local name | Peru, Ceviche, Cebiche |
| Short story | 2 to 3 sentences on origin and culture |
| Difficulty, time, servings | Medium, 40 min, 4 |
| Ingredients | Amount, unit, name, optional substitute |
| Steps | Text, optional timer, optional photo |
| Diet tags | Gluten-free, vegetarian, contains fish |
| Reference photos | 2 to 3 photos for the AI |
| Pack and version | Base pack, v1 |
| Languages | English at launch; Spanish and Czech next |

## Platform and architecture

We build with Compose Multiplatform: the game logic and the screens are written once for Android and iOS. Native code is used only where a platform needs it, such as the camera. Compose Multiplatform for iOS has been stable since version 1.8.0 in May 2025; the closed test in month 4 confirms the quality on real iPhones.

Structure:
- Android app and iOS app: thin app shells plus the native camera. Ruben owns Android testing and Play Store; the iOS developer owns iOS testing and App Store.
- Shared Compose Multiplatform code (written once, by both): all screens (map, dish cards, cook mode, camera flow, profile, badges), game rules, data models, API client, offline cache, photo upload.
- Backend, shared by both apps, over an HTTPS API: accounts (sign-in, profile, plan and entitlements), recipe content (countries, dishes, content packs), photo storage (dish photos, reference photos), AI scoring (score and tip, monthly usage count). AI scoring calls an external AI vision model, paid per use.

**Working agreement**

1. Agree the backend contract (what each screen sends and receives) and the shared data models before building any screens.
2. Build the shared module first, with tests, so both apps start from working logic.
3. Keep one shared backlog, and split work by feature, not only by platform.
4. AI scoring runs on the backend, never in the app, so the API key stays secret and usage can be counted.

The choice of backend service, map library and AI model is left for the technical design.

UI design: see docs/design/README.md (screens, palette, fonts, map states) and docs/design/STATUS.md (what is implemented).

## Later phases

These are deliberately out of the MVP; the profile design above keeps the door open for each.

| Phase | Features | Monetization link |
| --- | --- | --- |
| 2. Social | Friends list, follow, see friends' maps and dish photos, likes | Builds the audience that paid features need |
| 3. Rivalry | Contested countries: a friend can retake a country with a higher score; head-to-head dish duels; private leagues; weekly challenges | Premium leagues and challenges |
| 4. Monetization | Premium subscription, paid content packs, cosmetics | Revenue |
| 5. Extras | Shopping list, more languages, video steps, seasonal events, partner brands | Partnerships, seasonal packs |

## Success, risks and open questions

### Success metrics for the MVP

- Activation: share of new players who finish their first conquest within 7 days.
- Retention: share who conquer a second country within 30 days.
- Engagement: dishes cooked per active player per month.
- Quality: average rating players give the AI feedback (a thumbs up or down after each score).
- Cost: AI cost per scoring and per active player, to size the later free limit.

Targets are set after the first test group, not guessed now.

### Risks

| Risk | Mitigation |
| --- | --- |
| AI scoring feels unfair or random | Score look and resemblance only, show the three parts, add a thumbs up or down, tune with real photos before launch |
| Cheating with internet photos | In-app camera only, no gallery upload. A photo of a screen or printout is still possible, so the AI flags those and the backend rejects duplicate photos; matters more once rivalry exists |
| Recipe content takes longer than code | Start with 30 countries, test recipes in parallel with development |
| Two developers drift apart | Shared Kotlin module and the backend contract agreed first; one shared backlog |
| App store review and privacy rules | Account deletion, privacy policy and GDPR export built into the MVP |
| Players cooking once and leaving | Easy first dish, badges for streaks, monthly new countries |

### Open questions

- [ ] Final app name
- [ ] Final list of 30 launch countries and dishes
- [ ] Score needed for a dish to count: is 50 right?
- [ ] "Upload image" on the dish screen: in-app camera only, or gallery allowed?
- [ ] Top bar stat: Conquered %, Chef XP, or both?
- [ ] Which iOS parts, if any, need native code (camera, map, share sheet)?
- [ ] Launch languages: English only, or English, Spanish and Czech?
- [ ] Who tests and photographs the recipes?

### Timeline

Public launch about 5 months from the start, with a closed test group from month 4.

1. Plan and set up (month 1): spec and design, backend contract, first 10 recipes tested.
2. Build core loop (months 2 to 3): map, recipes, cook mode, photo and AI score, accounts, profile. Gate: full loop works on both platforms.
3. Polish and test (month 4): badges, onboarding, all 30 countries, closed test group. Gate: testers return for a second dish.
4. Launch (month 5): store submission, fixes from testers, public release.

If a gate is not met, the following phase moves rather than the scope growing. The 6-month buffer covers app store review and recipe testing.
