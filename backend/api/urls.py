from django.urls import path

from api import auth_views, views

urlpatterns = [
    path("auth/google", auth_views.GoogleSignInView.as_view()),
    path("auth/apple", auth_views.AppleSignInView.as_view()),
    path("auth/refresh", auth_views.RefreshView.as_view()),
    path("auth/logout", auth_views.LogoutView.as_view()),
    path("home", views.HomeView.as_view()),
    path("settings", views.SettingsView.as_view()),
    path("passport", views.PassportView.as_view()),
    path("passport/countries/<str:code>", views.PassportCountryView.as_view()),
    path("countries/<str:code>/dishes", views.CountryDishesView.as_view()),
    path("dishes/<str:dishId>", views.DishView.as_view()),
    path("dishes/<str:dishId>/steps", views.DishStepsView.as_view()),
    path("attempts", views.AttemptCreateView.as_view()),
    path("attempts/<str:attemptId>/review", views.ReviewRequestView.as_view()),
]
