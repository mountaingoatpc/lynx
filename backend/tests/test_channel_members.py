from tests.conftest import auth_header


def test_create_channel_with_member_uuids(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    invitee, invitee_token = user_factory.create("Invitee")

    response = client.post(
        "/channels",
        json={"name": "team-updates", "member_uuids": [str(invitee["uuid"])]},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    members = client.get(
        f"/channels/{channel['uuid']}/members",
        headers=auth_header(owner_token),
    )
    assert members.status_code == 200
    member_ids = {member["user_uuid"] for member in members.json()}
    assert str(owner["uuid"]) in member_ids
    assert str(invitee["uuid"]) in member_ids

    invitee_channels = client.get("/channels", headers=auth_header(invitee_token))
    assert invitee_channels.status_code == 200
    assert any(ch["uuid"] == channel["uuid"] for ch in invitee_channels.json())


def test_non_member_cannot_list_members(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    outsider, outsider_token = user_factory.create("Outsider")

    response = client.post(
        "/channels",
        json={"name": "private-room"},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    members = client.get(
        f"/channels/{channel['uuid']}/members",
        headers=auth_header(outsider_token),
    )
    assert members.status_code == 403


def test_non_owner_cannot_invite(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    member, member_token = user_factory.create("Member")
    target, _ = user_factory.create("Target")

    response = client.post(
        "/channels",
        json={"name": "ops", "member_uuids": [str(member["uuid"])]},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    invite = client.post(
        f"/channels/{channel['uuid']}/members",
        json={"user_uuids": [str(target["uuid"])]},
        headers=auth_header(member_token),
    )
    assert invite.status_code == 403


def test_owner_can_remove_member(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    member, _ = user_factory.create("Member")

    response = client.post(
        "/channels",
        json={"name": "support", "member_uuids": [str(member["uuid"])]},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    remove = client.delete(
        f"/channels/{channel['uuid']}/members/{member['uuid']}",
        headers=auth_header(owner_token),
    )
    assert remove.status_code == 204

    members = client.get(
        f"/channels/{channel['uuid']}/members",
        headers=auth_header(owner_token),
    )
    assert members.status_code == 200
    member_ids = {member_row["user_uuid"] for member_row in members.json()}
    assert str(member["uuid"]) not in member_ids


def test_direct_channel_rejects_invite(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    other, _ = user_factory.create("Other")
    extra, _ = user_factory.create("Extra")

    response = client.post(
        "/channels/direct",
        json={"user_uuid": str(other["uuid"])},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    invite = client.post(
        f"/channels/{channel['uuid']}/members",
        json={"user_uuids": [str(extra["uuid"])]},
        headers=auth_header(owner_token),
    )
    assert invite.status_code == 403


def test_search_excludes_current_user(client, user_factory):
    owner, owner_token = user_factory.create("Searchable Owner")
    user_factory.create("Searchable Teammate")

    response = client.get(
        "/users/search",
        params={"q": "Searchable"},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 200
    results = response.json()
    assert all(user["uuid"] != str(owner["uuid"]) for user in results)
    assert any("Searchable" in user["display_name"] for user in results)


def test_join_is_blocked_for_group_channels(client, user_factory):
    owner, owner_token = user_factory.create("Owner")
    outsider, outsider_token = user_factory.create("Outsider")

    response = client.post(
        "/channels",
        json={"name": "invite-only"},
        headers=auth_header(owner_token),
    )
    assert response.status_code == 201
    channel = response.json()
    user_factory.track_channel(channel["uuid"])

    join = client.post(
        f"/channels/{channel['uuid']}/join",
        headers=auth_header(outsider_token),
    )
    assert join.status_code == 403
