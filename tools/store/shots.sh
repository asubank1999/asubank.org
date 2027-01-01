#!/usr/bin/env bash
# The screens shown on the store pages: name|tab|path|query|appearance
SCREENS="home|home||| 
search|search||calculus|
subjects|home|/banks/subjects||
lectures|@|/app/lectures||
planner|home|/app/planner||
cards|home|/app/flashcards||
stats|home|/app/stats||
mark|home|/app/finalmark||
absences|home|/app/absences||
focus|home|/app/focus||
dark|home|||2"
SCREENS=$(echo "$SCREENS" | sed 's/ *$//')
