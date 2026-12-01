package dev.oneforallsurvival.phone.net;

/**
 * Ce qui passe par les antennes d'un trajet tant qu'il est ouvert : un appel, une visio (FaceTime) ou un message. Un
 * message n'est ouvert que le temps de sa distribution (même appel, même tic) : son coût en FE est ponctuel
 * ({@code PhoneNetwork#messageSent}), pas par tic.
 */
public enum TrafficKind {
    CALL,
    FACETIME,
    MESSAGE
}
