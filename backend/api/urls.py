from django.urls import path

from api import views

urlpatterns = [
    path("home", views.HomeView.as_view()),
    path("settings", views.SettingsView.as_view()),
    path("passport", views.PassportView.as_view()),
    path("passport/countries/<str:code>", views.PassportCountryView.as_view()),
    path("attempts", views.AttemptCreateView.as_view()),
    path("attempts/<str:attemptId>/review", views.ReviewRequestView.as_view()),
]
