##QuestLog: Project Proposal
##Abstract

QuestLog is a web application designed to help students manage their academic lives through a gamified, all-in-one productivity platform. Many students struggle to keep track of assignments, deadlines, and course schedules across multiple platforms, switching between their university portal, calendar apps, and note-taking tools just to stay organized. QuestLog solves this by bringing everything into one place while making the experience engaging through game-like mechanics that reward students for building consistent study habits.

##The Problem

As students ourselves, we know how easy it is to lose track of things during the semester. Deadlines are spread out across Canvas, course websites, syllabuses, emails, and sometimes just what the professor said in lecture. On top of that, students have work, clubs, and their personal lives. Most of us end up using a mix of a calendar, a notes app, and memory, and something always slips through.

The other half of the problem is motivation. Even when students know what they must do, it is hard to start on boring tasks, and procrastination builds up until everything is due in the same week.

So the problem is really two things:

Students don't have one place to see everything they need to do.
Students don't have much motivation to keep up with it consistently.

##How Students Solve This Right Now

Most students use a combination of tools, and none of them fully solve the problem.

Canvas: shows assignment due dates, but only for courses that use it. It doesn't help you plan when to do the work or include anything outside of school.
Google Calendar: good for scheduling classes and events, but not built for tracking tasks, and it doesn't care whether you finish anything.
To-do apps (Todoist, Notion, MyStudyLife): let students write down tasks and organize them by course, but they are plain and it is easy to stop opening them after the first few weeks.

##How QuestLog Makes This Better

QuestLog combines the useful parts of these tools into one app built specifically for students. Instead of using Canvas for deadlines, Google Calendar for schedules, and a separate app for to-dos, students can see their courses, tasks, and calendar together.

Unlike regular to-do apps, QuestLog gives students a reason to keep using it with streaks, badges, and a shop, similar to Duolingo and Habitica.
Unlike Habitica, everything is organized around courses and deadlines, and it connects to the calendar students are already using.
The reminder system helps students before it's too late, instead of only showing them what they missed.

We think QuestLog is mainly educational, even though it has game parts. The game features are there to help students build better study habits, manage their time better, and stay on top of their courses. The entertainment side is just what keeps them motivated to use it.

##Target Audience

Our target audience is post-secondary students, especially university and college students like us who are taking several courses at once and have a lot of deadlines to keep track of. High school students could also use it, but we are mainly designing it around how a university semester works.

##Scope and Epics
##Epic 1: Course Management System

The foundation of QuestLog is its Course Management System (CMS), which allows students to build a personal academic profile.

Students manually add their courses, including course name, code, schedule, and instructor. This is the backbone for every other feature in the app.
QuestLog cross-references courses with Google Calendar to map out the student's existing schedule and automatically flag conflicts or overlaps between classes and planned activities.
A priority system helps students decide which commitments take precedence when conflicts arise.
Every other feature (assignment tracking, study plan generation, habit rewards) pulls from this course data.

Status: adding courses is already working in our current deployment.

##Epic 2: Profiles and Accounts

This epic covers user accounts and the profile page.

Registration, login, and profile creation
Display of a student's badges, streaks, and level
Like Duolingo, new users are asked to set a streak goal (for example, one or two weeks) and are given a simple plan to reach it
Profile customization using items unlocked from the shop

##Epic 3: Calendar and Task Management

This epic is the main planner part of the app.

Students can manually add tasks with due dates and link them to courses.
QuestLog works out which tasks are most urgent based on how close they are and shows those first.
Sets up the Google Calendar API connection. QuestLog reads the student's existing events and shows them together with their QuestLog tasks in one calendar view. The CMS uses this same calendar data for conflict checking.
A study plan generator looks at upcoming deadlines and suggests when to start each assignment, so work is spread out instead of crammed at the end.
Stretch goal: a "save the date" feature that pulls events out of emails. Gmail access is difficult to get, so this depends on time.

##Epic 4: Notifications and Reminders

This epic makes sure students actually hear about their deadlines.

In-app and email notifications, with student-chosen timing and frequency
A daily morning summary of tasks, classes, and deadlines
Reminders that become more frequent as an urgent deadline gets closer
A streak-saver reminder if a task isn't finished that day
Quiet hours so students aren't notified at 2am
Emails sent using the Resend API

##Epic 5: Shop and Rewards System

This epic is what makes QuestLog feel like a game.

Students earn XP and coins by finishing tasks and keeping streaks.
Coins can be spent in the shop on themes, avatars, profile frames, and icons.
Students can buy streak freezes, which protect their streak on a busy day.
Limited-time seasonal items (such as exam season or holiday themes) keep things interesting throughout the year.

##APIs

QuestLog will use two web REST APIs:

API                                 Used for	                                                          Where

Google Calendar API	    Reads a student's calendar events over HTTPS after they give          	Calendar and Task Management (show events                           permission through Google sign-in                                       alongside tasks) and CMS (detect overlaps)
                                
Resend API	            Sends reminder emails and daily summaries over HTTPS	                  Notifications and Reminders

##Is This Enough Work for Five People?

We think it is. Each member owns one epic, and each epic has several smaller features inside it, so everyone has a major feature to work on. The epics also depend on each other, since rewards need tasks to be completed and notifications need deadlines from the calendar, so we will need to work together and agree on how the parts connect.

##AI Usage Disclosure

Generative AI was used during this project as a support tool. It was used for:

- Explaining concepts and answering questions (for example, Git workflows, OAuth, and Agile practices)
- Help with debugging and troubleshooting errors
- Help with solving bugs across all contributors' code
- Suggestions for code and documentation

All AI-generated suggestions were reviewed, tested, and modified by our team. We understand the code we submitted and take full responsibility for the final work.
